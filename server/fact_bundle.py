"""Every outlet's wording of a highlighted fact, grouped like the article's view card.

A highlight's comparison pages come from FindingComparison. An article may also carry `frame_context["fact_bundles"]`:
per finding id, the outlets that word the same fact, in groups and in display order:

  {finding id: [{"label": "이 기사와 다른 쪽",
                 "rows": [{"article": id, "phrase": "잠식", "scope": "BODY", "sentence": [start, end],
                           "marker": [start, end]}]}]}

Politics and society are grouped by tone relative to the marked words (이 기사와 같은 쪽 / 사실만 전한 곳 / 이 기사와
다른 쪽, or 좋게 그린 곳 / 나쁘게 그린 곳 when the marked words only tell the fact); economy by the side of the economy
the words look from (이 기사와 같은 관점 / '국내 산업·기업 관점 · 우려' / 사실만 전한 곳). Only wordings that tell the
fact differently are stored, plus the wording of each outlet already on a comparison page so that page has a group. It
is produced offline and reviewed before it is stored.

The API keeps the comparison pages and adds a page for each grouped outlet that has none, its sentence and words
checked against the article text as comparison pages are. Pages follow the group order and carry their group's label;
the groups list every wording once, identical wordings of several outlets merged into one row.
"""

from __future__ import annotations

import re
from uuid import UUID

from .models import Article, ArticleVisibility, TextScope

MAX_PHRASE = 80
MAX_LABEL = 40
MAX_PAGES = 16
_ENDINGS = re.compile(r"(했습니다|했다|합니다|한다|됐습니다|됐다|된다|습니다|었다|았다|였다|다)$")


def wording_key(phrase: str) -> str:
    """Identical wordings share a key: spaces, punctuation and a sentence ending do not count."""
    return _ENDINGS.sub("", re.sub(r"[\s\W_]+", "", phrase)) or phrase


def _span(value) -> bool:
    return (isinstance(value, list) and len(value) == 2
            and all(isinstance(v, int) and not isinstance(v, bool) for v in value))


def _uuid(value) -> bool:
    try:
        UUID(str(value))
    except ValueError:
        return False
    return True


def _row(row) -> bool:
    return (isinstance(row, dict) and _uuid(row.get("article"))
            and isinstance(row.get("phrase"), str) and 0 < len(row["phrase"].strip()) <= MAX_PHRASE
            and row.get("scope") in (TextScope.TITLE, TextScope.BODY)
            and _span(row.get("sentence")) and _span(row.get("marker")))


def stored_groups(article: Article) -> tuple[dict[str, list[tuple[str, list[dict]]]], dict[str, Article]]:
    """(finding id -> [(label, rows)], article id -> visible grouped article), or ({}, {}) when the article has none."""
    raw = (article.frame_context or {}).get("fact_bundles")
    if not isinstance(raw, dict):
        return {}, {}
    groups: dict[str, list[tuple[str, list[dict]]]] = {}
    for finding_id, items in raw.items():
        if not isinstance(items, list):
            continue
        clean = []
        for item in items:
            if not isinstance(item, dict) or not isinstance(item.get("label"), str) or not item["label"].strip():
                continue
            rows = [row for row in item.get("rows") or [] if _row(row)]
            if rows:
                clean.append((item["label"].strip()[:MAX_LABEL], rows))
        if clean:
            groups[str(finding_id)] = clean
    ids = {row["article"] for items in groups.values() for _, rows in items for row in rows}
    found = {str(a.id): a for a in Article.objects
             .filter(id__in=ids, visibility=ArticleVisibility.VISIBLE, publisher__is_active=True,
                     story_cluster__isnull=False)
             .exclude(id=article.id).select_related("publisher")} if ids else {}
    return groups, found


def _evidence(row: dict, target: Article) -> dict | None:
    text = target.title if row["scope"] == TextScope.TITLE else target.body_text
    (s_start, s_end), (m_start, m_end) = row["sentence"], row["marker"]
    if not (0 <= s_start <= m_start < m_end <= s_end <= len(text)) or text[m_start:m_end] != row["phrase"]:
        return None
    return {
        "scope": row["scope"],
        "sentence": {"start": s_start, "end": s_end, "text": text[s_start:s_end]},
        "marker": {"start_in_sentence": m_start - s_start, "end_in_sentence": m_end - s_start,
                   "text": row["phrase"]},
        "target_owner": "",
        "target_speaker_label": "",
        "comparison_summary": "",
    }


def grouped_pages(groups: list[tuple[str, list[dict]]], found: dict[str, Article], pages: list[dict],
                  source: Article, publisher_payload) -> tuple[list[dict], list[dict]]:
    """(the pages in group order, each with its "group", plus a page per grouped outlet that had none; the groups as
    [{label, rows: [{phrase, article_ids}]}]). Without groups the pages are returned as they are."""
    for page in pages:
        page["group"] = ""
    if not groups:
        return pages, []
    by_article = {page["article_id"]: page for page in pages}
    publishers = {page["publisher"]["code"] for page in pages}
    made: set[str] = set()
    ordered: list[dict] = []
    placed: set[str] = set()
    out: list[dict] = []
    for label, rows in groups:
        merged: dict[str, dict] = {}
        for row in rows:
            page = by_article.get(row["article"])
            if page is None:
                target = found.get(row["article"])
                evidence = _evidence(row, target) if target is not None else None
                if evidence is None or target.publisher_id == source.publisher_id:
                    continue
                publisher = publisher_payload(target.publisher)
                if publisher["code"] in publishers or len(pages) + len(made) >= MAX_PAGES:
                    continue  # one page per outlet
                publishers.add(publisher["code"])
                made.add(str(target.id))
                page = by_article[row["article"]] = {
                    "article_id": str(target.id),
                    "publisher": publisher,
                    "title": target.title,
                    "published_at": target.published_at,
                    "original_url": target.canonical_url,
                    "body": target.body_text,
                    "evidence": [evidence],
                    "group": "",
                }
            elif page["article_id"] in made:
                # another wording of an added page: its passage too; comparison pages keep their stored evidence
                evidence = _evidence(row, found[row["article"]])
                if evidence is None:
                    continue
                if evidence not in page["evidence"]:
                    page["evidence"].append(evidence)
            if page["article_id"] not in placed:
                placed.add(page["article_id"])
                page["group"] = label
                ordered.append(page)
            entry = merged.setdefault(wording_key(row["phrase"]), {"phrase": row["phrase"], "article_ids": []})
            if page["article_id"] not in entry["article_ids"]:
                entry["article_ids"].append(page["article_id"])
        if merged:
            out.append({"label": label, "rows": list(merged.values())})
    ordered += [page for page in pages if page["article_id"] not in placed]
    return ordered, out
