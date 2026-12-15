"""Make every shown comparison go both ways: when article A's highlight compares B's words, B's words get a highlight
(or an existing one at that place) that compares A's words back.

Inserts only: an existing finding that covers the target words is reused as it is (text, categories, explanation and
order unchanged) and gains a comparison to the source; otherwise a new finding is made at the target words, with the
source finding's categories, the pair's own comparison summary as explanation, and a shared proposition of the
target's current cluster. A comparison the API would not show (hidden, inactive, ungrounded) is no evidence. A finding
that already shows three publishers gets no fourth (the API shows three). Every inserted id is journaled so the run can
be undone.

  mirror_links.py apply <journal.json> --yes [--articles <ids.json>]   whole database, or only links touching these
  mirror_links.py undo <journal.json> --yes
As a module: mirror(article_ids=None) -> (stats, inserted ids)
"""
import json
import os
import sys
import uuid
from collections import Counter, defaultdict
from pathlib import Path

if __name__ == "__main__":
    sys.path.insert(0, str(Path(__file__).resolve().parent.parent.parent))  # the repository root
    os.environ.setdefault("DJANGO_SETTINGS_MODULE", "server.settings")
    sys.stdout.reconfigure(encoding="utf-8")
    import django

    django.setup()

from django.db import transaction  # noqa: E402
from server.models import ExpressionFinding, FindingComparison, SharedProposition  # noqa: E402
from server.news_queries import _valid_comparison, _valid_finding  # noqa: E402

NS = uuid.UUID("2b6f0c1e-7d43-4a8e-9f51-3c0e5a7d9b22")
MAX_PUBLISHERS = 100  # the API shows every publisher since the three-page cap was lifted


def check(obj) -> None:
    """The model's own checks without a query per object: related rows are passed as objects (or written in this
    transaction) and uniqueness is the database constraint's, which fails the whole transaction."""
    obj.full_clean(exclude=FKS, validate_unique=False, validate_constraints=False)


FKS = ["article", "story_cluster", "shared_proposition", "expression_finding", "target_article"]


def mirror(article_ids=None):
    """Reads once (the comparisons, every finding of their target articles with its comparisons, the propositions),
    decides in memory as rows are added, and writes in bulk."""
    stats, inserted = Counter(), {"findings": [], "comparisons": [], "propositions": []}
    rows = FindingComparison.objects.select_related(
        "expression_finding__article__publisher", "expression_finding__shared_proposition",
        "target_article__publisher")
    if article_ids is not None:
        ids = list(article_ids)
        rows = rows.filter(expression_finding__article_id__in=ids) | rows.filter(target_article_id__in=ids)
    with transaction.atomic():
        rows = list(rows)
        targets = {c.target_article_id: c.target_article for c in rows}
        at, count = defaultdict(list), Counter()  # (article, scope) -> findings in model order; article -> findings
        for f in ExpressionFinding.objects.filter(article_id__in=list(targets)):
            f.article = targets[f.article_id]  # loaded already; the comparison's checks read it
            at[(f.article_id, f.source_scope)].append(f)
            count[f.article_id] += 1
        linked = defaultdict(list)  # finding id -> [(target article, its publisher, scope, sentence start, end)]
        for r in FindingComparison.objects.filter(expression_finding__article_id__in=list(targets)).values_list(
                "expression_finding_id", "target_article_id", "target_article__publisher_id", "target_scope",
                "target_sentence_start", "target_sentence_end"):
            linked[r[0]].append(r[1:])
        props = {}
        for p in SharedProposition.objects.filter(
                story_cluster_id__in={a.story_cluster_id for a in targets.values()}).order_by("created_at", "id"):
            props.setdefault((p.story_cluster_id, p.normalized_proposition), p)
        new_props, new_findings, new_comps = [], [], []
        for c in rows:
            src, tgt = c.expression_finding, c.target_article
            if not _valid_finding(src, src.article) or not _valid_comparison(c, src.article):
                stats["not shown, skipped"] += 1
                continue
            candidates = [f for f in at[(tgt.id, c.target_scope)]
                          if f.marker_start < c.target_marker_end and f.marker_end > c.target_marker_start]
            back = next((f for f in candidates if f.marker_start == c.target_marker_start
                         and f.marker_end == c.target_marker_end), None) or next(iter(candidates), None)
            if back and any(x[0] == src.article_id for x in linked[back.id]):
                stats["already both ways"] += 1
                continue
            if back is not None:
                pubs = {x[1] for x in linked[back.id]}
                if src.article.publisher_id not in pubs and len(pubs) >= MAX_PUBLISHERS:
                    stats["back finding already shows three publishers"] += 1
                    continue
            if back is None:
                label = src.shared_proposition.normalized_proposition if src.shared_proposition_id else "같은 사건"
                prop = props.get((tgt.story_cluster_id, label))
                if prop is None:
                    prop = SharedProposition(id=uuid.uuid5(NS, f"prop:{tgt.story_cluster_id}:{label}"),
                                             story_cluster_id=tgt.story_cluster_id, normalized_proposition=label,
                                             comparison_overview="")
                    check(prop)
                    props[(tgt.story_cluster_id, label)] = prop
                    new_props.append(prop)
                    inserted["propositions"].append(str(prop.id))
                back = ExpressionFinding(
                    id=uuid.uuid5(NS, f"finding:{c.id}"), article=tgt, source_scope=c.target_scope,
                    source_sentence_start=c.target_sentence_start, source_sentence_end=c.target_sentence_end,
                    source_sentence_text=c.target_sentence_text, marker_start=c.target_marker_start,
                    marker_end=c.target_marker_end, marker_text=c.target_marker_text, categories=src.categories,
                    explanation=c.comparison_summary or src.explanation,
                    display_order=count[tgt.id], shared_proposition=prop)
                check(back)
                at[(tgt.id, c.target_scope)].append(back)
                count[tgt.id] += 1
                new_findings.append(back)
                inserted["findings"].append(str(back.id))
                stats["findings added"] += 1
            if any(x[0] == src.article_id and x[2:] == (src.source_scope, src.source_sentence_start,
                                                         src.source_sentence_end) for x in linked[back.id]):
                stats["same sentence already linked"] += 1
                continue
            comp = FindingComparison(
                id=uuid.uuid5(NS, f"comparison:{c.id}"), expression_finding=back, target_article=src.article,
                target_scope=src.source_scope, target_sentence_start=src.source_sentence_start,
                target_sentence_end=src.source_sentence_end, target_sentence_text=src.source_sentence_text,
                target_marker_start=src.marker_start, target_marker_end=src.marker_end,
                target_marker_text=src.marker_text, target_owner=c.target_owner,
                target_speaker_label=c.target_speaker_label, comparison_summary=c.comparison_summary,
                display_rank=len(linked[back.id]))
            check(comp)
            linked[back.id].append((src.article_id, src.article.publisher_id, src.source_scope,
                                    src.source_sentence_start, src.source_sentence_end))
            new_comps.append(comp)
            inserted["comparisons"].append(str(comp.id))
            stats["comparisons added"] += 1
        SharedProposition.objects.bulk_create(new_props, batch_size=500)
        ExpressionFinding.objects.bulk_create(new_findings, batch_size=500)
        FindingComparison.objects.bulk_create(new_comps, batch_size=500)
    return stats, inserted


def undo(journal):
    with transaction.atomic():
        FindingComparison.objects.filter(id__in=journal["comparisons"]).delete()
        ExpressionFinding.objects.filter(id__in=journal["findings"]).delete()
        SharedProposition.objects.filter(id__in=journal["propositions"], findings__isnull=True).delete()


if __name__ == "__main__":
    mode, path = sys.argv[1], Path(sys.argv[2])
    if "--yes" not in sys.argv:
        sys.exit("writes to the configured database: pass --yes")
    if mode == "undo":
        undo(json.loads(path.read_text(encoding="utf-8")))
        print("undone", path)
    else:
        only = None
        if "--articles" in sys.argv:
            only = json.loads(Path(sys.argv[sys.argv.index("--articles") + 1]).read_text(encoding="utf-8"))
        if path.exists():
            sys.exit(f"{path} exists: a journal is never overwritten")
        stats, inserted = mirror(only)
        path.write_text(json.dumps(inserted, ensure_ascii=False, indent=1), encoding="utf-8")
        print(dict(stats), "| journal", path)
