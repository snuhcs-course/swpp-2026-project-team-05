"""Database side of the post-import stages S7 (sibling comparisons) and S8 (wording tone); the model side is
server/analysis/staged/enrich.py and the command is `manage.py enrich_comparisons`.

S7. Comparisons are stored around one highlight of a hub article: hub → B, hub → C. B and C, two outlets that state
the same content, are often not compared to each other. `sibling_pairs` lists every such pair (different publishers,
visible and grounded sides, not yet linked both ways); after the judge, `sibling_plan` turns each shown pair into one
FindingComparison per direction. A row hangs on the existing finding at that side's location (exact span, or the one
finding of the same sentence whose marker overlaps it); its target location, owner and speaker are copied from the
hub's reviewed comparison row. A finding that already compares that article or publisher gets no row. Inserts only.

S8. One tone per highlight, stored on the highlight's own article as frame_context["wording_tone"] = {finding id:
POS | FACT | NEG}; server/wording_tone.py reads it, so a wording reads the same from either side of a comparison.

Nothing here calls a model. Plans are plain JSON; apply writes in one transaction; rollback / restore undo exactly
what apply wrote.
"""

from __future__ import annotations

import hashlib
import itertools
import uuid
from collections import defaultdict

from django.db import transaction

from .analysis.staged.enrich import LABELS, TONES
from .models import Article, ArticleVisibility, ExpressionFinding, FindingComparison, TextScope
from .news_queries import _comparison_pages, _valid_finding


def _text(article: Article, scope: str) -> str:
    return article.title if scope == TextScope.TITLE else article.body_text


def _grounded(article: Article, scope: str, start: int, end: int, text: str) -> bool:
    body = _text(article, scope)
    return 0 <= start < end <= len(body) and body[start:end] == text


def _shown(article: Article) -> bool:
    return (article.visibility == ArticleVisibility.VISIBLE and article.publisher.is_active
            and article.story_cluster_id is not None)


# ---------- S7 ----------

def _side(row: FindingComparison) -> dict:
    t = row.target_article
    return {"article": str(t.id), "publisher": t.publisher.name_ko, "publisher_id": str(t.publisher_id),
            "scope": row.target_scope, "sentence": [row.target_sentence_start, row.target_sentence_end],
            "sentence_text": row.target_sentence_text, "marker": [row.target_marker_start, row.target_marker_end],
            "marker_text": row.target_marker_text, "owner": row.target_owner, "speaker": row.target_speaker_label}


def _where(side: dict) -> tuple:
    return (side["article"], side["scope"], *side["marker"])


def sibling_pairs() -> list[dict]:
    """Read-only. One entry per unordered location pair, with a stable id; `hub` is the first hub found."""
    links, by_hub = set(), defaultdict(list)
    rows = FindingComparison.objects.select_related(
        "expression_finding__article__publisher", "target_article__publisher")
    for row in rows:
        f = row.expression_finding
        links.add((str(f.article_id), f.source_scope, f.marker_start, f.marker_end, str(row.target_article_id)))
        by_hub[f.id].append(row)
    pairs = {}
    for group in by_hub.values():
        hub = group[0].expression_finding
        if not _shown(hub.article):
            continue
        good, publishers = [], set()
        for row in sorted(group, key=lambda r: (r.display_rank, str(r.id))):
            t = row.target_article
            if (t.id == hub.article_id or not _shown(t) or t.publisher_id == hub.article.publisher_id
                    or t.publisher_id in publishers
                    or not _grounded(t, row.target_scope, row.target_sentence_start, row.target_sentence_end,
                                     row.target_sentence_text)
                    or not _grounded(t, row.target_scope, row.target_marker_start, row.target_marker_end,
                                     row.target_marker_text)):
                continue
            publishers.add(t.publisher_id)
            good.append(row)
        for x, y in itertools.combinations(good, 2):
            a, b = sorted((_side(x), _side(y)), key=_where)
            if (_where(a) + (b["article"],)) in links and (_where(b) + (a["article"],)) in links:
                continue
            key = _where(a) + _where(b)
            if key in pairs:
                continue
            pid = "p" + hashlib.sha256("|".join(map(str, key)).encode("utf-8")).hexdigest()[:12]
            pairs[key] = {"id": pid, "a": a, "b": b,
                          "hub": {"article": str(hub.article_id), "publisher": hub.article.publisher.name_ko,
                                  "marker_text": hub.marker_text}}
    return sorted(pairs.values(), key=lambda p: p["id"])


def _finding_at(side: dict) -> tuple[ExpressionFinding | None, str]:
    found = list(ExpressionFinding.objects.filter(article_id=side["article"], source_scope=side["scope"]))
    s, e = side["marker"]
    exact = [f for f in found if (f.marker_start, f.marker_end) == (s, e)]
    if exact:
        return exact[0], "exact"
    over = [f for f in found if f.marker_start < e and s < f.marker_end
            and f.source_sentence_start <= s and e <= f.source_sentence_end]
    if len(over) == 1:
        return over[0], "overlap"
    return None, "ambiguous" if over else "none"


def sibling_plan(pairs: list[dict], verdicts: dict[str, dict]) -> dict:
    """Read-only. {"rows": rows to insert, "skipped": {reason: count}} for the pairs judged "show"."""
    rows, skipped = [], defaultdict(int)
    for pair in pairs:
        v = verdicts.get(pair["id"]) or {}
        if v.get("verdict") != "show":
            continue
        summary = (v.get("summary") or "").strip()
        label = LABELS.get(v.get("code") or "")
        if (not label or not summary.startswith(label + ":") or f"'{pair['a']['marker_text']}'" not in summary
                or f"'{pair['b']['marker_text']}'" not in summary):
            skipped["summary not quoting both phrases under its label"] += 1
            continue
        for src, tgt in (("a", "b"), ("b", "a")):
            source, target = pair[src], pair[tgt]
            finding, how = _finding_at(source)
            if finding is None:
                skipped[f"no finding at the source location ({how})"] += 1
                continue
            article = Article.objects.select_related("publisher").get(id=target["article"])
            if not (_grounded(article, target["scope"], *target["sentence"], target["sentence_text"])
                    and _grounded(article, target["scope"], *target["marker"], target["marker_text"])):
                skipped["target not grounded"] += 1
                continue
            existing = list(finding.comparisons.select_related("target_article"))
            planned = [r for r in rows if r["finding"] == str(finding.id)]
            if any(c.target_article.publisher_id == article.publisher_id for c in existing) \
                    or any(r["target_publisher_id"] == str(article.publisher_id) for r in planned):
                skipped["already compared to that publisher"] += 1
                continue
            rank = max([c.display_rank for c in existing] + [r["display_rank"] for r in planned] + [0]) + 1
            rows.append({
                "id": str(uuid.uuid4()), "pair": pair["id"], "attach": how, "finding": str(finding.id),
                "target_article": target["article"], "target_publisher_id": str(article.publisher_id),
                "target_scope": target["scope"], "target_sentence": target["sentence"],
                "target_sentence_text": target["sentence_text"], "target_marker": target["marker"],
                "target_marker_text": target["marker_text"], "target_owner": target["owner"],
                "target_speaker_label": target["speaker"], "comparison_summary": summary, "display_rank": rank,
            })
    return {"rows": rows, "skipped": dict(skipped)}


@transaction.atomic
def apply_sibling_rows(rows: list[dict]) -> int:
    for r in rows:
        FindingComparison.objects.create(
            id=r["id"], expression_finding_id=r["finding"], target_article_id=r["target_article"],
            target_scope=r["target_scope"], target_sentence_start=r["target_sentence"][0],
            target_sentence_end=r["target_sentence"][1], target_sentence_text=r["target_sentence_text"],
            target_marker_start=r["target_marker"][0], target_marker_end=r["target_marker"][1],
            target_marker_text=r["target_marker_text"], target_owner=r["target_owner"],
            target_speaker_label=r["target_speaker_label"], comparison_summary=r["comparison_summary"],
            display_rank=r["display_rank"])
    return len(rows)


@transaction.atomic
def rollback_sibling_rows(ids: list[str]) -> int:
    deleted, _ = FindingComparison.objects.filter(id__in=ids).delete()
    return deleted


# ---------- S8 ----------

def tone_items(only_missing: bool = True) -> list[dict]:
    """Read-only. Every shown highlight with at least one comparison page; with `only_missing`, only those whose
    article has no stored tone for them."""
    findings = (ExpressionFinding.objects
                .filter(article__visibility=ArticleVisibility.VISIBLE, article__publisher__is_active=True)
                .select_related("article__publisher")
                .prefetch_related("comparisons__target_article__publisher"))
    items = []
    for f in findings:
        if only_missing and str(f.id) in ((f.article.frame_context or {}).get("wording_tone") or {}):
            continue
        if not _valid_finding(f, f.article):
            continue
        others = []
        for page in _comparison_pages(f, f.article):
            e = next((e for e in page["evidence"] if e["scope"] == "BODY" and e["marker"]["text"].strip()), None) \
                or next((e for e in page["evidence"] if e["marker"]["text"].strip()), None)
            if e:
                others.append({"publisher": page["publisher"]["name"], "phrase": e["marker"]["text"]})
        if not others:
            continue
        start = f.marker_start - f.source_sentence_start
        items.append({"id": str(f.id), "article": str(f.article_id), "publisher": f.article.publisher.name_ko,
                      "sentence": f.source_sentence_text, "marker": [start, start + len(f.marker_text)],
                      "others": others})
    return items


@transaction.atomic
def apply_tones(labels: dict[str, str]) -> tuple[dict, int]:
    """Merges the labels into each article's stored tones; ids of highlights that no longer exist are dropped.
    Returns ({article id: previous "wording_tone" value or None}, tones written)."""
    by_article = defaultdict(dict)
    labels = {k: v for k, v in labels.items() if v in TONES}
    for f in ExpressionFinding.objects.filter(id__in=list(labels)).only("id", "article_id"):
        by_article[str(f.article_id)][str(f.id)] = labels[str(f.id)]
    previous = {}
    for article in Article.objects.select_for_update().filter(id__in=list(by_article)):
        context = dict(article.frame_context or {})
        old = context.get("wording_tone")
        previous[str(article.id)] = old
        alive = {str(i) for i in article.findings.values_list("id", flat=True)}
        merged = {k: v for k, v in (old if isinstance(old, dict) else {}).items() if k in alive}
        merged.update(by_article[str(article.id)])
        context["wording_tone"] = merged
        article.frame_context = context
        article.save(update_fields=["frame_context"])
    return previous, sum(len(v) for v in by_article.values())


@transaction.atomic
def restore_tones(previous: dict) -> int:
    for article in Article.objects.select_for_update().filter(id__in=list(previous)):
        context = dict(article.frame_context or {})
        if previous[str(article.id)] is None:
            context.pop("wording_tone", None)
        else:
            context["wording_tone"] = previous[str(article.id)]
        article.frame_context = context
        article.save(update_fields=["frame_context"])
    return len(previous)
