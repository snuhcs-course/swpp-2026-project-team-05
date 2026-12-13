"""Server-side article-search rules shared by the feed API."""

from __future__ import annotations

import re
import unicodedata

from django.db.models import Case, IntegerField, Q, Value, When


MAX_QUERY_LENGTH = 100
MIN_QUERY_LENGTH = 1
MAX_EXCERPT_LENGTH = 180
_LEGACY_CAPTION_WRAPPER = re.compile(
    r"^[ 	]*\|[ 	]*([▲△ⓒ©Ⓒ][^\r\n]*?)[ 	]*\|[ 	]*(?=\r?$)",
    re.MULTILINE,
)


def normalize_search_query(raw: str | None) -> str:
    """Return the stable query used by validation, caching, and cursors."""
    if not raw:
        return ""
    normalized = unicodedata.normalize("NFC", raw.strip())
    return re.sub(r"\s+", " ", normalized)


def article_search_conditions(query: str, publisher_ids, *, short_page: bool):
    # Put all three alternatives on Article so PostgreSQL can combine their
    # indexes. The small publisher lookup runs independently of the corpus.
    publisher = Q(publisher_id__in=publisher_ids)
    if short_page and all("가" <= char <= "힣" for char in query):
        # No case mapping is needed for Hangul syllables. Avoid uppercasing
        # every stored body when a short query cannot use the trigram index.
        return Q(title__contains=query), publisher, Q(body_text__contains=query)
    return (Q(title__icontains=query), publisher,
            Q(body_text__icontains=query))


def apply_article_search(queryset, conditions):
    """Filter and rank article matches without materializing the corpus."""
    title, publisher, body = conditions
    rank = Case(
        When(title, then=Value(0)),
        When(publisher, then=Value(1)),
        default=Value(2),
        output_field=IntegerField(),
    )
    return queryset.filter(title | publisher | body).annotate(search_rank=rank)


def short_search_page(queryset, conditions, *, rank, position, size):
    """Read only the tiers needed to serve a short, count-free search."""
    title, publisher, body = conditions
    tiers = (title, publisher & ~title, body & ~(title | publisher))
    rows = []
    for tier in range(rank if rank is not None else 0, len(tiers)):
        matches = tiers[tier]
        if tier == rank:
            matches &= position
        batch = queryset.filter(matches).annotate(search_rank=Value(tier))
        rows.extend(batch.order_by("-published_at", "-id")[:size - len(rows)])
        if len(rows) == size:
            break
    return rows


def search_excerpt(body: str, query: str) -> str | None:
    """Build one bounded, plain-text excerpt around the first body match."""
    if "|" in body:
        body = _LEGACY_CAPTION_WRAPPER.sub(r"\1", body)
    match = re.search(re.escape(query), body, flags=re.IGNORECASE)
    if match is None:
        return None
    if len(body) <= MAX_EXCERPT_LENGTH:
        return body

    # Reserve space for ellipses before choosing a window around the match.
    leading_context = (MAX_EXCERPT_LENGTH - len(query)) // 2
    start = max(0, match.start() - leading_context)
    end = min(len(body), start + MAX_EXCERPT_LENGTH)
    if end == len(body):
        start = max(0, end - MAX_EXCERPT_LENGTH)

    prefix = "…" if start > 0 else ""
    suffix = "…" if end < len(body) else ""
    available = MAX_EXCERPT_LENGTH - len(prefix) - len(suffix)
    if end - start > available:
        end = start + available
    return f"{prefix}{body[start:end]}{suffix}"
