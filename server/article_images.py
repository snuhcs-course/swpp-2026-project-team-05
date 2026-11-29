"""Image-only metadata registration. Never imports, fetches, or edits article text."""

import json
import os
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import unquote, urlsplit
from uuid import UUID

from django.conf import settings
from django.db import transaction
from django.db.models import OuterRef, Q, Subquery

from .models import Article, ArticleImage



class ImageManifestError(ValueError):
    pass


def thumbnail_url_expression(article_id_field="pk"):
    """One indexed scalar projection, never a per-row application query."""
    return Subquery(ArticleImage.objects.filter(article_id=OuterRef(article_id_field))
                    .order_by("display_order").values("url")[:1])


def safe_image_url(value):
    try:
        _public_url(value)
    except ImageManifestError:
        return None
    return value


def _public_url(url):
    if not isinstance(url, str) or not url or len(url) > 2048:
        raise ImageManifestError("image URL must be a non-empty string of at most 2048 characters")
    try:
        parsed = urlsplit(url)
        if (parsed.scheme != "https" or not parsed.hostname or parsed.username is not None
                or parsed.password is not None or parsed.port not in (None, 443)
                or "?" in url or "#" in url or "\\" in url
                or any(char.isspace() or ord(char) < 32 for char in url)):
            raise ValueError
        path = unquote(parsed.path)
        if any(part in (".", "..") for part in path.split("/")) or "\\" in path:
            raise ValueError
    except ValueError:
        raise ImageManifestError("image URL must be stable public HTTPS without credentials, query, or fragment") from None
    return parsed


def validate_image(image, *, body_length, require_bucket=True):
    fields = {"url", "width", "height", "body_offset", "caption", "alt_text"}
    if (not isinstance(image, dict) or set(image) - fields
            or not {"url", "width", "height", "body_offset"} <= image.keys()):
        raise ImageManifestError("each image requires url, width, height and explicit body_offset")
    parsed = _public_url(image["url"])
    for key in ("width", "height"):
        if type(image[key]) is not int or not 0 < image[key] <= 2147483647:
            raise ImageManifestError("image dimensions must be positive 32-bit integers")
    offset = image["body_offset"]
    if offset is not None and (type(offset) is not int or not 0 <= offset <= body_length):
        raise ImageManifestError("body_offset must be null or a code-point insertion boundary in the stored body")
    for key in ("caption", "alt_text"):
        value = image.get(key)
        if value is not None and (not isinstance(value, str) or "\x00" in value):
            raise ImageManifestError(f"{key} must be plain text or null")
    if require_bucket:
        base = settings.ARTICLE_IMAGE_BASE_URL.rstrip("/")
        if not base:
            raise ImageManifestError("configure ARTICLE_IMAGE_BASE_URL to the public article-images bucket")
        allowed = _public_url(base)
        if (allowed.path != "/storage/v1/object/public/article-images"
                or parsed.netloc != allowed.netloc
                or not parsed.path.startswith(allowed.path + "/")
                or not parsed.path.removeprefix(allowed.path + "/").strip("/")):
            raise ImageManifestError("image URL is outside the configured public article-images bucket")
    return {key: image.get(key) for key in ("url", "width", "height", "body_offset", "caption", "alt_text")}


def validate_images(images, *, body_length, require_bucket=True):
    if not isinstance(images, list):
        raise ImageManifestError("images must be an explicit array (use [] to clear)")
    result = [validate_image(image, body_length=body_length, require_bucket=require_bucket) for image in images]
    positions = [image["body_offset"] for image in result if image["body_offset"] is not None]
    if positions != sorted(positions):
        raise ImageManifestError("positioned images must follow nondecreasing body offsets")
    return result


def article_images_payload(article):
    # One query for the full detail list; summaries/analysis never call this path.
    result = []
    for image in article.images.all():
        try:
            result.append(validate_image({
                key: getattr(image, key)
                for key in ("url", "width", "height", "body_offset", "caption", "alt_text")
            }, body_length=len(article.body_text), require_bucket=False))
        except ImageManifestError:
            continue
    positions = [image["body_offset"] for image in result if image["body_offset"] is not None]
    return result if positions == sorted(positions) else []


@dataclass(frozen=True)
class ImageCounts:
    changed: int = 0
    cleared: int = 0
    unchanged: int = 0
    positioned: int = 0
    unplaced: int = 0


def _write_backup(path, manifest):
    # Exclusive creation prevents accidental loss of an earlier restore point.
    with Path(path).open("x", encoding="utf-8") as backup:
        json.dump(manifest, backup, ensure_ascii=False, indent=2)
        backup.write("\n")
        backup.flush()
        os.fsync(backup.fileno())


@transaction.atomic
def set_article_images(manifest, *, backup_path=None, dry_run=False):
    if not isinstance(manifest, dict) or set(manifest) != {"articles"} or not isinstance(manifest["articles"], list):
        raise ImageManifestError("manifest must contain one articles array")
    entries, selectors = [], Q(pk__in=[])
    for entry in manifest["articles"]:
        if (not isinstance(entry, dict) or not {"images", "content_hash"} <= entry.keys()
                or set(entry) - {"article_id", "canonical_url", "content_hash", "images"}
                or not ({"article_id", "canonical_url"} & entry.keys())):
            raise ImageManifestError("each entry requires article_id or canonical_url, content_hash and images")
        article_id, canonical = None, entry.get("canonical_url")
        if "article_id" in entry:
            try:
                article_id = UUID(entry["article_id"])
            except (ValueError, TypeError, AttributeError):
                raise ImageManifestError("article_id must be a UUID string") from None
            selectors |= Q(pk=article_id)
        if "canonical_url" in entry:
            if not isinstance(canonical, str) or not canonical:
                raise ImageManifestError("canonical_url must be the exact stored URL")
            selectors |= Q(canonical_url=canonical)
        entries.append((article_id, canonical, entry["content_hash"], entry["images"]))
    if not entries:
        return ImageCounts()
    # Lock the immutable parent as the common serialization point for image writers.
    rows = Article.objects.filter(selectors).only("id", "canonical_url", "content_hash", "body_text").order_by("id")
    if not dry_run:
        rows = rows.select_for_update()
    rows = list(rows)
    by_id, by_url = {row.id: row for row in rows}, {row.canonical_url: row for row in rows}
    seen, updates, restore = set(), [], []
    counts = dict(changed=0, cleared=0, unchanged=0, positioned=0, unplaced=0)
    for article_id, canonical, content_hash, images in entries:
        row = by_id.get(article_id) if article_id is not None else by_url.get(canonical)
        if row is None or (canonical is not None and row.canonical_url != canonical):
            raise ImageManifestError("unknown article or conflicting article_id/canonical_url")
        if row.id in seen:
            raise ImageManifestError("duplicate article target")
        seen.add(row.id)
        if not isinstance(content_hash, str) or content_hash != row.content_hash:
            raise ImageManifestError("content_hash must match the locked article")
        desired = validate_images(images, body_length=len(row.body_text))
        counts["positioned"] += sum(image["body_offset"] is not None for image in desired)
        counts["unplaced"] += sum(image["body_offset"] is None for image in desired)
        # Do not make a lossy backup of malformed existing rows.
        previous = list(row.images.values("url", "width", "height", "body_offset", "caption", "alt_text"))
        previous = validate_images(previous, body_length=len(row.body_text))
        if previous == desired:
            counts["unchanged"] += 1
            continue
        counts["changed" if desired else "cleared"] += 1
        restore.append({"article_id": str(row.id), "content_hash": row.content_hash, "images": previous})
        updates.append((row.id, desired))
    if updates and not dry_run:
        if backup_path is None:
            raise ImageManifestError("--backup is required before applying image changes")
        _write_backup(backup_path, {"articles": restore})
        for article_id, images in updates:
            ArticleImage.objects.filter(article_id=article_id).delete()
            ArticleImage.objects.bulk_create([
                ArticleImage(article_id=article_id, display_order=index, **image)
                for index, image in enumerate(images)
            ])
    return ImageCounts(**counts)
