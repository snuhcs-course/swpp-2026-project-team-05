"""Conservative, offline proposal for an additive stored-comparison repair.

Not part of request handling or ingestion. Input is a consistent six-table
snapshot; output contains inserts only and their existing evidence IDs.
"""

from collections import Counter, defaultdict
from hashlib import sha256
import json
from uuid import UUID, uuid5


NAMESPACE = UUID("354b061f-318d-4cee-918a-74a33f9bb114")
TABLES = {
    "publishers": "frameless_publisher", "clusters": "frameless_story_cluster",
    "articles": "frameless_article", "propositions": "frameless_shared_proposition",
    "findings": "frameless_expression_finding", "comparisons": "frameless_finding_comparison",
}
CATEGORY_WORDING = {
    "A": ("발언을 전하는 동사에서", "같은 내용을 전하면서 주장·시인·의혹처럼 전하는 방식이 다릅니다."),
    "B": ("발언을 가리키는 말에서",),
    "C": ("같은 행위를 서술하면서",),
    "D": ("같은 수치나 정도를 전하면서",),
    "E": ("평가나 감정이 담긴 말", "같은 장면을 전하면서"),
    "F": ("같은 대상을 부르면서", "같은 대상을 서로 다른 이름으로 부릅니다."),
    "G": ("확신과 출처를 나타내는 말에서",),
}
NEUTRAL_SUMMARIES = {
    "같은 내용을 전하면서 평가나 감정이 담긴 말이 다릅니다.",
    "같은 행위를 서술하면서 말의 세기가 다릅니다.",
    "같은 내용을 전하면서 주장·시인·의혹처럼 전하는 방식이 다릅니다.",
    "같은 수치나 정도를 전하면서 크기를 강조하는 정도가 다릅니다.",
    "같은 대상을 서로 다른 이름으로 부릅니다.",
}


def digest(data):
    return sha256(json.dumps(data, ensure_ascii=False, sort_keys=True,
                             separators=(",", ":")).encode()).hexdigest()


def verify_plan(snapshot, plan, current):
    if digest(snapshot) != digest(current):
        raise ValueError("Database changed since the backup; capture and review again.")
    if plan != build_plan(snapshot):
        raise ValueError("Proposal differs from its deterministic evidence; review again.")


def _id(kind, *parts):
    return str(uuid5(NAMESPACE, ":".join([kind, *map(str, parts)])))


def _location(row, *, comparison=False):
    if comparison:
        return (row["target_article_id"], row["target_scope"],
                row["target_marker_start"], row["target_marker_end"])
    return row["article_id"], row["source_scope"], row["marker_start"], row["marker_end"]


def _grounded(article, scope, sentence_start, sentence_end, sentence, start, end, quote):
    if scope not in {"TITLE", "BODY"}:
        return False
    text = article["title"] if scope == "TITLE" else article["body_text"]
    return (0 <= sentence_start <= start < end <= sentence_end <= len(text)
            and text[sentence_start:sentence_end] == sentence and text[start:end] == quote)


def build_plan(data):
    articles = {r["id"]: r for r in data["articles"]}
    publishers = {r["id"]: r for r in data["publishers"]}
    findings = {r["id"]: r for r in data["findings"]}
    propositions = {r["id"]: r for r in data["propositions"]}
    skipped = Counter()

    def available(a):
        return (a["visibility"] == "VISIBLE" and a["story_cluster_id"]
                and publishers[a["publisher_id"]]["is_active"])

    valid_findings = {
        f["id"] for f in findings.values()
        if available(articles[f["article_id"]])
        and f["shared_proposition_id"] in propositions
        and _grounded(articles[f["article_id"]], f["source_scope"],
                      f["source_sentence_start"], f["source_sentence_end"],
                      f["source_sentence_text"], f["marker_start"], f["marker_end"], f["marker_text"])
    }
    valid, displayable_ids = [], set()
    for c in data["comparisons"]:
        f = findings[c["expression_finding_id"]]
        a, b = articles[f["article_id"]], articles[c["target_article_id"]]
        if (f["id"] not in valid_findings or not available(b) or a["id"] == b["id"]
                or not _grounded(b, c["target_scope"], c["target_sentence_start"],
                                 c["target_sentence_end"], c["target_sentence_text"],
                                 c["target_marker_start"], c["target_marker_end"], c["target_marker_text"])):
            skipped["invalid_or_unavailable_evidence"] += 1
            continue
        displayable_ids.add(c["id"])
        if a["publisher_id"] == b["publisher_id"] or not c["comparison_summary"].strip():
            skipped["missing_pair_explanation_or_same_publisher"] += 1
            continue
        valid.append(c)

    owners = defaultdict(set)
    for c in valid:
        owners[_location(c, comparison=True)].add((c["target_owner"], c["target_speaker_label"]))

    def pair_evidence(c):
        f = findings[c["expression_finding_id"]]
        a, b = articles[f["article_id"]], articles[c["target_article_id"]]
        first = f'{publishers[a["publisher_id"]]["name_ko"]} «{f["marker_text"]}»'
        second = f'{publishers[b["publisher_id"]]["name_ko"]} «{c["target_marker_text"]}»'
        summary = c["comparison_summary"].strip()
        named_pair = first in summary and second in summary
        if summary not in NEUTRAL_SUMMARIES and not named_pair:
            return None, ""
        codes = [code for code, words in CATEGORY_WORDING.items()
                 if code in f["categories"] and any(word in summary for word in words)]
        if len(codes) != 1:
            return None, ""
        return codes[0], summary if named_pair else f"{first} / {second}. {summary}"

    groups = defaultdict(list)
    for c in valid:
        source = findings[c["expression_finding_id"]]
        ownership = owners[_location(source)]
        if len(ownership) != 1:
            skipped["unknown_or_conflicting_source_ownership"] += 1
            continue
        code, note = pair_evidence(c)
        groups[_location(c, comparison=True)].append((c, code, note, next(iter(ownership))))

    by_location = {_location(f): f for f in findings.values()}
    occupied = defaultdict(list)
    for f in findings.values():
        occupied[(f["article_id"], f["source_scope"])].append((f["marker_start"], f["marker_end"]))
    orders = defaultdict(lambda: -1)
    for f in findings.values():
        orders[f["article_id"]] = max(orders[f["article_id"]], f["display_order"])
    by_finding = defaultdict(list)
    for c in data["comparisons"]:
        by_finding[c["expression_finding_id"]].append(c)
    new = {"propositions": [], "findings": [], "comparisons": []}
    provenance = {}

    for location, candidates in sorted(groups.items()):
        article_id, scope, start, end = location
        existing = by_location.get(location)
        if existing and existing["id"] not in valid_findings:
            skipped["invalid_existing_finding"] += len(candidates)
            continue
        if not existing:
            if any(start < e and s < end for s, e in occupied[(article_id, scope)]):
                skipped["overlapping_existing_marker"] += len(candidates)
                continue
            if not any(code for _, code, _, _ in candidates):
                skipped["no_pair_specific_classification"] += len(candidates)
                continue
        finding_id = existing["id"] if existing else _id("finding", *location)
        old_comparisons = by_finding[finding_id]
        keys = {(c["target_article_id"], c["target_scope"], c["target_sentence_start"],
                 c["target_sentence_end"]) for c in old_comparisons}
        pages = {}
        # Match the existing API's first article per publisher and three-page cap.
        for old in sorted(old_comparisons, key=lambda c: (c["display_rank"], c["id"])):
            if old["id"] not in displayable_ids:
                continue
            a = articles[old["target_article_id"]]
            if a["publisher_id"] not in pages and len(pages) < 3:
                pages[a["publisher_id"]] = a["id"]
        rank = max((c["display_rank"] for c in old_comparisons), default=-1)
        additions, notes, codes, evidence_ids = [], [], set(), []
        for c, code, note, owner in sorted(candidates, key=lambda x: (x[1] is None, x[0]["id"])):
            f = findings[c["expression_finding_id"]]
            a = articles[f["article_id"]]
            key = (a["id"], f["source_scope"], f["source_sentence_start"], f["source_sentence_end"])
            if key in keys:
                skipped["existing_reverse_sentence"] += 1
                continue
            if ((a["publisher_id"] in pages and pages[a["publisher_id"]] != a["id"])
                    or (a["publisher_id"] not in pages and len(pages) == 3)):
                skipped["publisher_page_limit"] += 1
                continue
            keys.add(key)
            pages[a["publisher_id"]] = a["id"]
            rank += 1
            additions.append({
                "id": _id("comparison", finding_id, *key), "expression_finding_id": finding_id,
                "target_article_id": a["id"], "target_scope": f["source_scope"],
                "target_sentence_start": f["source_sentence_start"],
                "target_sentence_end": f["source_sentence_end"],
                "target_sentence_text": f["source_sentence_text"],
                "target_marker_start": f["marker_start"], "target_marker_end": f["marker_end"],
                "target_marker_text": f["marker_text"], "target_owner": owner[0],
                "target_speaker_label": owner[1], "comparison_summary": c["comparison_summary"],
                "display_rank": rank,
            })
            if code:
                codes.add(code)
                if note not in notes:
                    notes.append(note)
            evidence_ids.append(c["id"])
        if not additions:
            continue
        if not existing:
            if not codes:
                skipped["no_selected_classified_pair"] += len(additions)
                continue
            representative = candidates[0][0]
            prop_id = _id("proposition", *location)
            explanation = "\n\n".join(notes)
            new["propositions"].append({
                "id": prop_id, "story_cluster_id": articles[article_id]["story_cluster_id"],
                "normalized_proposition": representative["target_sentence_text"],
                "comparison_overview": explanation,
            })
            orders[article_id] += 1
            new["findings"].append({
                "id": finding_id, "article_id": article_id, "source_scope": scope,
                "source_sentence_start": representative["target_sentence_start"],
                "source_sentence_end": representative["target_sentence_end"],
                "source_sentence_text": representative["target_sentence_text"],
                "marker_start": start, "marker_end": end,
                "marker_text": representative["target_marker_text"], "categories": sorted(codes),
                "explanation": explanation, "shared_proposition_id": prop_id,
                "display_order": orders[article_id],
            })
            occupied[(article_id, scope)].append((start, end))
        new["comparisons"].extend(additions)
        provenance[finding_id] = evidence_ids
    return {"base_digest": digest(data), "inserts": new, "evidence": provenance,
            "skipped": dict(sorted(skipped.items()))}
