"""Explicit suffix-only maintenance. Ordinary article imports stay immutable."""
from copy import deepcopy
import json
import os
from pathlib import Path

from django.db import transaction
from django.utils import timezone
from django.utils.dateparse import parse_datetime

from .article_body_formatting import validate_body_formatting
from .article_footers import clean_article_footer
from .models import Article, ArticleImage, ExpressionFinding, FindingComparison, StoryCluster
from .news_import import article_content_hash


FIELDS = ("body_text", "content_hash", "body_formatting", "updated_at")


def write_private(path, value):
    fd = os.open(Path(path), os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "w") as stream:
        json.dump(value, stream, ensure_ascii=False, indent=2)
        stream.flush()
        os.fsync(stream.fileno())


def snapshot(article):
    return {field: (article.updated_at.isoformat() if field == "updated_at"
                    else deepcopy(getattr(article, field))) for field in FIELDS}


def _span(text, start, end, quote):
    if (type(start) is not int or type(end) is not int or not 0 <= start < end <= len(text)
            or text[start:end] != quote):
        raise ValueError("source evidence would lose exact grounding")


def _structured(value, *, article, body):
    """Validate nested scope spans and preserve any formerly grounded strings.

    Free-form explanations need not be verbatim source quotes. But a string that
    was grounded in this article must not disappear into the removed suffix.
    """
    if isinstance(value, dict):
        if "scope" in value:
            if value["scope"] not in {"BODY", "TITLE"} or not {"start", "end", "text"} <= value.keys():
                raise ValueError("unknown structured source evidence")
            text = body if value["scope"] == "BODY" else article.title
            _span(text, value["start"], value["end"], value["text"])
        # Enum codes/identifiers are metadata, not source quotes (e.g. A/C may
        # occur only inside "All rights"/"Copyright" in a Korean article).
        for key, child in value.items():
            if key in {"code", "scope", "stance", "position", "kind", "side", "article",
                       "article_id", "id", "key", "tone", "direction", "channels"} and isinstance(child, str):
                continue
            _structured(child, article=article, body=body)
    elif isinstance(value, list):
        for child in value:
            _structured(child, article=article, body=body)
    elif isinstance(value, str) and value.strip():
        if value in article.body_text and value not in body and value not in article.title:
            raise ValueError("structured source words would be removed")


def validate_evidence(article, body, formatting):
    """Lock and check all coordinate-bearing dependents, without modifying them."""
    for finding in ExpressionFinding.objects.select_for_update().filter(article=article).order_by("pk"):
        if finding.source_scope not in {"TITLE", "BODY"}:
            raise ValueError("unknown finding source scope")
        text = article.title if finding.source_scope == "TITLE" else body
        _span(text, finding.source_sentence_start, finding.source_sentence_end, finding.source_sentence_text)
        _span(text, finding.marker_start, finding.marker_end, finding.marker_text)
    for comparison in FindingComparison.objects.select_for_update().filter(target_article=article).order_by("pk"):
        if comparison.target_scope not in {"TITLE", "BODY"}:
            raise ValueError("unknown comparison target scope")
        text = article.title if comparison.target_scope == "TITLE" else body
        _span(text, comparison.target_sentence_start, comparison.target_sentence_end, comparison.target_sentence_text)
        _span(text, comparison.target_marker_start, comparison.target_marker_end, comparison.target_marker_text)
    for image in ArticleImage.objects.select_for_update().filter(article=article).order_by("pk"):
        if image.body_offset is not None and not 0 <= image.body_offset <= len(body):
            raise ValueError("image position would be removed")
    validate_body_formatting(formatting, title=article.title, body=body,
                             content_hash=article_content_hash(article.title, body))
    for value in (article.economic_context, article.frame_context):
        if value is not None and not isinstance(value, dict):
            raise ValueError("unknown structured article evidence")
        _structured(value, article=article, body=body)
    # Some legacy tables refer to articles outside their current cluster. Check
    # every table that names this article, not just article.story_cluster.
    for cluster in StoryCluster.objects.select_for_update().exclude(issue_table=None).order_by("pk"):
        if str(article.id) in json.dumps(cluster.issue_table):
            _structured(cluster.issue_table, article=article, body=body)


def corrected_snapshot(article):
    if article.content_hash != article_content_hash(article.title, article.body_text):
        raise ValueError("stored article content hash is invalid")
    body = clean_article_footer(article.body_text, article.canonical_url)
    if body == article.body_text:
        return None
    validate_body_formatting(article.body_formatting, title=article.title,
                             body=article.body_text, content_hash=article.content_hash)
    formatting = deepcopy(article.body_formatting)
    content_hash = article_content_hash(article.title, body)
    if formatting is not None:
        formatting["content_hash"] = content_hash
    validate_evidence(article, body, formatting)
    return {"body_text": body, "content_hash": content_hash,
            "body_formatting": formatting, "updated_at": timezone.now().isoformat()}


@transaction.atomic
def prepare_manifest(path):
    entries, excluded = [], []
    for article in Article.objects.select_for_update().order_by("pk"):
        if clean_article_footer(article.body_text, article.canonical_url) == article.body_text:
            continue
        try:
            after = corrected_snapshot(article)
        except ValueError as exc:
            excluded.append({"article_id": str(article.id), "reason": str(exc)})
            continue
        entries.append({"article_id": str(article.id), "content_hash": article.content_hash,
                        "cut_at": len(after["body_text"])})
    manifest = {"version": 1, "entries": entries, "excluded": excluded}
    write_private(path, manifest)
    return manifest


@transaction.atomic
def apply_manifest(manifest, *, apply=False, backup=None, restore=False):
    if not isinstance(manifest, dict) or manifest.get("version") != 1 or not isinstance(manifest.get("entries"), list):
        raise ValueError("invalid footer manifest")
    entries = manifest["entries"]
    ids = [str(entry["article_id"]) for entry in entries]
    if len(ids) != len(set(ids)):
        raise ValueError("duplicate article IDs")
    articles = {str(a.id): a for a in Article.objects.select_for_update().filter(id__in=ids).order_by("pk")}
    changes, journal = [], []
    for entry in entries:
        article = articles[entry["article_id"]]
        before = snapshot(article)
        if restore:
            if before != entry["after"]:
                raise ValueError("corrected article changed since backup; refusing rollback")
            after = entry["before"]
            if set(after) != set(FIELDS):
                raise ValueError("invalid backup fields")
            if (article_content_hash(article.title, after["body_text"]) != after["content_hash"]
                    or clean_article_footer(after["body_text"], article.canonical_url) != article.body_text
                    or after["body_text"] == article.body_text):
                raise ValueError("backup is not an exact inverse footer correction")
            validate_evidence(article, after["body_text"], after["body_formatting"])
        else:
            if article.content_hash != entry["content_hash"]:
                raise ValueError("stored article changed; prepare the manifest again")
            after = corrected_snapshot(article)
            if after is None or type(entry["cut_at"]) is not int or len(after["body_text"]) != entry["cut_at"]:
                raise ValueError("footer boundary changed or manifest was edited")
        timestamp = parse_datetime(after["updated_at"])
        if timestamp is None or timezone.is_naive(timestamp):
            raise ValueError("invalid article update timestamp")
        changes.append((article.pk, {**after, "updated_at": timestamp}))
        journal.append({"article_id": str(article.id), "before": before, "after": after})
    if apply:
        if backup is None:
            raise ValueError("--apply requires a new --backup path")
        # All rows validate before creating a backup or making the first write.
        write_private(backup, {"version": 1, "entries": journal})
        for pk, values in changes:
            Article.objects.filter(pk=pk).update(**values)
    return len(changes)
