"""Other outlets' wordings of a highlighted fact.

A highlight's comparison pages show a few outlets in full. An article may also carry
`frame_context["fact_bundles"]`: per finding id, the other articles that word the same fact differently, each with its
words ('국내에서 인기를 끌면서' -> '테슬라 전기차의 수입이 크게 늘면서', '국내 시장을 빠르게 잠식하면서'). Only
wordings that present the fact differently are stored; restating the same number or a synonym is left out. It is
produced offline and reviewed before it is stored; the API passes it on, naming each article by its publisher and
leaving out articles that are not visible, the article itself, and articles already shown as comparison pages.
"""

from __future__ import annotations

from .models import Article, ArticleVisibility

MAX_PHRASE = 80
MAX_PHRASES = 3
MAX_OUTLETS = 12


def _phrases(raw) -> list[str]:
    if not isinstance(raw, list):
        return []
    out = []
    for value in raw:
        if isinstance(value, str) and 0 < len(value.strip()) <= MAX_PHRASE and value.strip() not in out:
            out.append(value.strip())
    return out[:MAX_PHRASES]


def other_wordings_by_finding(article: Article, publisher_payload) -> dict[str, list[dict]]:
    """finding id -> [{article_id, publisher, phrases}] in stored order, or {} when the article has none."""
    raw = (article.frame_context or {}).get("fact_bundles")
    if not isinstance(raw, dict):
        return {}
    ids = {item.get("article") for rows in raw.values() if isinstance(rows, list)
           for item in rows if isinstance(item, dict) and isinstance(item.get("article"), str)}
    found = {str(a.id): a for a in Article.objects
             .filter(id__in=ids, visibility=ArticleVisibility.VISIBLE, publisher__is_active=True)
             .exclude(id=article.id).select_related("publisher")} if ids else {}
    out: dict[str, list[dict]] = {}
    for finding_id, rows in raw.items():
        if not isinstance(rows, list):
            continue
        items = []
        for item in rows:
            if not isinstance(item, dict) or item.get("article") not in found:
                continue
            phrases = _phrases(item.get("phrases"))
            if phrases:
                target = found[item["article"]]
                items.append({"article_id": str(target.id), "publisher_id": target.publisher_id,
                              "publisher": publisher_payload(target.publisher), "phrases": phrases})
        if items:
            out[str(finding_id)] = items
    return out


def other_wordings(rows: list[dict], pages: list[dict], source: Article) -> list[dict]:
    """The stored rows minus outlets already on a comparison page or the source's own, one row per publisher."""
    shown = {page["article_id"] for page in pages}
    shown_publishers = {page["publisher"]["code"] for page in pages}
    out, used = [], {source.publisher_id}
    for row in rows:
        if (row["article_id"] in shown or row["publisher"]["code"] in shown_publishers
                or row["publisher_id"] in used):
            continue
        used.add(row["publisher_id"])
        out.append({"article_id": row["article_id"], "publisher": row["publisher"], "phrases": row["phrases"]})
    return out[:MAX_OUTLETS]
