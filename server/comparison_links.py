"""Database side of the sibling links and wording tones that pipeline/steps/expand_compare2.py decides; written by
pipeline/steps/expand_db_patch.py right after an event's comparisons (server/analysis/staged/wording.py is the model
side).

Sibling links. Comparisons are stored around one highlight of a hub article: hub → B, hub → C, and back. B and C were
each kept for the hub's highlight; when they state the same fact they are linked to each other too, so every outlet
of the group shows the same list. `sibling_rows` turns each link into one FindingComparison per direction: the row
hangs on the finding at that side's words (exact span, or the one finding of the same sentence whose marker overlaps
them) and points at the other side's words. A finding that already compares that publisher gets no row. Inserts only.

Wording tone. One tone per highlight, stored on the highlight's own article as frame_context["wording_tone"] =
{finding id: POS | FACT | NEG}; server/wording_tone.py reads it, so a wording reads the same from either side.

Nothing here calls a model. apply writes in one transaction; delete_rows / restore_tones undo exactly what was written.
Reads are batched (one query per kind of row, not per link) and writes are bulk, so a whole batch of events takes
seconds on a remote database.
"""

from __future__ import annotations

import uuid
from collections import defaultdict

from django.db import transaction

from .analysis.staged.wording import TONES
from .models import Article, ExpressionFinding, FindingComparison, TextScope

NS = uuid.UUID("0c9b7c4e-52b1-4f0e-8d0a-7a61c2f4e913")


def _text(article: Article, scope: str) -> str:
    return article.title if scope == TextScope.TITLE else article.body_text


def _grounded(article: Article, scope: str, start: int, end: int, text: str) -> bool:
    body = _text(article, scope)
    return 0 <= start < end <= len(body) and body[start:end] == text


def preload(article_ids) -> dict:
    """A finding_at cache for these articles in one query ({(article id, scope): findings}, every scope present)."""
    ids = {str(i) for i in article_ids}
    cache = {(i, scope): [] for i in ids for scope in TextScope.values}
    for f in ExpressionFinding.objects.filter(article_id__in=ids):
        cache[(str(f.article_id), f.source_scope)].append(f)
    return cache


def finding_at(article_id, scope: str, start: int, end: int,
               cache: dict | None = None) -> tuple[ExpressionFinding | None, str]:
    """The finding at these words: the exact span, else the one finding of the same sentence overlapping them.
    `cache` ({(article id, scope): findings}) saves queries when nothing is written in between."""
    key = (str(article_id), scope)
    found = cache.get(key) if cache is not None else None
    if found is None:
        found = list(ExpressionFinding.objects.filter(article_id=article_id, source_scope=scope))
        if cache is not None:
            cache[key] = found
    exact = [f for f in found if (f.marker_start, f.marker_end) == (start, end)]
    if exact:
        return exact[0], "exact"
    over = [f for f in found if f.marker_start < end and start < f.marker_end
            and f.source_sentence_start <= start and end <= f.source_sentence_end]
    if len(over) == 1:
        return over[0], "overlap"
    return None, "ambiguous" if over else "none"


def sibling_rows(links: list[dict]) -> dict:
    """Read-only. {"rows": rows to insert, "skipped": {reason: count}}.

    Each link: {"a": side, "b": side, "summary": str}; side = {article, scope, sentence: [s, e], sentence_text,
    marker: [s, e], marker_text, owner, speaker} with offsets in the stored title or body."""
    rows, skipped = [], defaultdict(int)
    planned = defaultdict(set)  # finding id -> publisher ids already given a row in this plan
    ids = {str(side["article"]) for link in links for side in (link["a"], link["b"])}
    findings = preload(ids)
    articles = {str(a.id): a for a in Article.objects.filter(id__in=ids)}
    existing_of = defaultdict(list)  # finding id -> [(publisher id, display rank)] stored now
    for fid, pub, rank in FindingComparison.objects.filter(expression_finding__article_id__in=ids).values_list(
            "expression_finding_id", "target_article__publisher_id", "display_rank"):
        existing_of[str(fid)].append((str(pub), rank))
    for link in links:
        for src, tgt in (("a", "b"), ("b", "a")):
            source, target = link[src], link[tgt]
            finding, how = finding_at(source["article"], source["scope"], *source["marker"], cache=findings)
            if finding is None:
                skipped[f"no finding at the source words ({how})"] += 1
                continue
            article = articles[str(target["article"])]
            if not (_grounded(article, target["scope"], *target["sentence"], target["sentence_text"])
                    and _grounded(article, target["scope"], *target["marker"], target["marker_text"])):
                skipped["target not grounded"] += 1
                continue
            existing = existing_of[str(finding.id)]
            pub = str(article.publisher_id)
            if any(p == pub for p, _ in existing) or pub in planned[str(finding.id)]:
                skipped["already compared to that publisher"] += 1
                continue
            planned[str(finding.id)].add(pub)
            rank = max([r for _, r in existing] + [0]) + len(planned[str(finding.id)])
            rows.append({
                "id": str(uuid.uuid5(NS, f"{finding.id}:{target['article']}:{target['scope']}:{target['marker']}")),
                "attach": how, "finding": str(finding.id), "target_article": str(target["article"]),
                "target_scope": target["scope"], "target_sentence": list(target["sentence"]),
                "target_sentence_text": target["sentence_text"], "target_marker": list(target["marker"]),
                "target_marker_text": target["marker_text"], "target_owner": target["owner"],
                "target_speaker_label": target["speaker"], "comparison_summary": link["summary"], "display_rank": rank,
            })
    return {"rows": rows, "skipped": dict(skipped)}


@transaction.atomic
def apply_rows(rows: list[dict]) -> int:
    FindingComparison.objects.bulk_create([FindingComparison(
        id=r["id"], expression_finding_id=r["finding"], target_article_id=r["target_article"],
        target_scope=r["target_scope"], target_sentence_start=r["target_sentence"][0],
        target_sentence_end=r["target_sentence"][1], target_sentence_text=r["target_sentence_text"],
        target_marker_start=r["target_marker"][0], target_marker_end=r["target_marker"][1],
        target_marker_text=r["target_marker_text"], target_owner=r["target_owner"],
        target_speaker_label=r["target_speaker_label"], comparison_summary=r["comparison_summary"],
        display_rank=r["display_rank"]) for r in rows], batch_size=500)
    return len(rows)


@transaction.atomic
def delete_rows(ids: list[str]) -> int:
    deleted, _ = FindingComparison.objects.filter(id__in=ids).delete()
    return deleted


@transaction.atomic
def apply_tones(labels: dict[str, str]) -> tuple[dict, int]:
    """Merges {finding id: tone} into each article's stored tones; ids of highlights that no longer exist are dropped.
    Returns ({article id: previous "wording_tone" value or None}, tones written)."""
    by_article = defaultdict(dict)
    labels = {k: v for k, v in labels.items() if v in TONES}
    for f in ExpressionFinding.objects.filter(id__in=list(labels)).only("id", "article_id"):
        by_article[str(f.article_id)][str(f.id)] = labels[str(f.id)]
    previous, alive, changed = {}, defaultdict(set), []
    for article_id, fid in ExpressionFinding.objects.filter(article_id__in=list(by_article)).values_list(
            "article_id", "id"):
        alive[str(article_id)].add(str(fid))
    for article in Article.objects.select_for_update().filter(id__in=list(by_article)).only("id", "frame_context"):
        context = dict(article.frame_context or {})
        old = context.get("wording_tone")
        previous[str(article.id)] = old
        merged = {k: v for k, v in (old if isinstance(old, dict) else {}).items() if k in alive[str(article.id)]}
        merged.update(by_article[str(article.id)])
        context["wording_tone"] = merged
        article.frame_context = context
        changed.append(article)
    Article.objects.bulk_update(changed, ["frame_context"], batch_size=200)
    return previous, sum(len(v) for v in by_article.values())


@transaction.atomic
def restore_tones(previous: dict) -> int:
    changed = []
    for article in Article.objects.select_for_update().filter(id__in=list(previous)).only("id", "frame_context"):
        context = dict(article.frame_context or {})
        if previous[str(article.id)] is None:
            context.pop("wording_tone", None)
        else:
            context["wording_tone"] = previous[str(article.id)]
        article.frame_context = context
        changed.append(article)
    Article.objects.bulk_update(changed, ["frame_context"], batch_size=200)
    return len(previous)
