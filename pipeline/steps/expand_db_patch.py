"""Replace the stored A-G findings of the analysed events with expand_compare2.py's result: only highlights with a
comparison a reader can feel, each with every such comparison (the paired article first). Nothing else of an event
changes: articles, feed visibility, frames, the issue table and the economic lens stay as stored.

Per event folder (matrix.json, issue_positions.json, direct_ag.json, expand_compare2.json):
  the event's articles are found in the database by canonical URL, every sentence and phrase is located again in the
  stored text (exact or whitespace-insensitive, unique), overlapping markers of one sentence keep the first (title
  first), and each finding links to the cluster's shared proposition for its issue or fact (created when missing).
  A paired comparison keeps its A-G code and explanation; an added comparison carries the code and a sentence for the
  kind of difference the judge named. Then every comparison is made to go both ways (mirror_links.py; its journal is
  written next to the backup), two comparisons of one highlight that state the same fact are linked to each other
  both ways (server/comparison_links.py; summary "같은 사실을 <A>는 '<a>'로(<tone>), <B>는 ..."), and every placed
  wording's tone is stored as frame_context["wording_tone"] (<backup>_links_journal.json holds the added link ids and
  the tones before).

  expand_db_patch.py rehearse <backup.json>       fresh SQLite test database: import the batch datasets, back up,
                                                   patch, check every payload, restore from the backup, compare
  expand_db_patch.py apply <backup.json> --yes     the configured database: back up the findings of these articles,
                                                   then patch in one transaction
  expand_db_patch.py restore <backup.json> --yes   the configured database: put the backed-up findings back
"""
import glob
import json
import os
import re
import sys
import uuid
from collections import Counter
from pathlib import Path

MODE, BACKUP = sys.argv[1], Path(sys.argv[2])
if MODE != "rehearse" and "--yes" not in sys.argv:
    sys.exit("apply and restore write to the configured database: pass --yes")
EVAL = Path(__file__).resolve().parent.parent
SERVER = EVAL.parent  # the repository root
if MODE == "rehearse":
    os.environ.pop("DATABASE_URL", None)  # never the remote database
    os.environ["FRAMELESS_USE_SQLITE"] = "1"
os.environ.setdefault("DJANGO_SETTINGS_MODULE", "server.settings")
sys.path[:0] = [str(SERVER)]
sys.stdout.reconfigure(encoding="utf-8")

import django  # noqa: E402

django.setup()
from django.core import serializers  # noqa: E402
from django.db import connection, transaction  # noqa: E402
from server.analysis.staged.dataset import _widen  # noqa: E402

E = EVAL / "econ_events"
FOLDERS = sorted(Path(p).parent for p in glob.glob(str(E / os.environ.get("EXPAND_BATCH", "ps_matrix*") / "*"
                                                         / "expand_compare2.json")))  # EXPAND_BATCH: one batch only
BATCHES = sorted({Path(p).name: Path(p) for d in (E, E / "event_issue_db")  # every imported batch, for rehearse
                  for p in glob.glob(str(d / "event_issue_dataset*_aligned.json"))}.values(), key=os.path.getmtime)
CODE = {"평가·감정이 실린 말": "E", "확신·전달 방식(주장·시인·폭로·의혹 등)": "A", "행위의 세기": "C",
        "대상을 부르는 이름": "F", "수치·정도 강조": "D", "초점·빠진 내용": None}
SUMMARY = {
    "평가·감정이 실린 말": "같은 내용을 전하면서 평가나 감정이 담긴 말이 다릅니다.",
    "확신·전달 방식(주장·시인·폭로·의혹 등)": "같은 내용을 전하면서 주장·시인·의혹처럼 전하는 방식이 다릅니다.",
    "행위의 세기": "같은 행위를 서술하면서 말의 세기가 다릅니다.",
    "대상을 부르는 이름": "같은 대상을 서로 다른 이름으로 부릅니다.",
    "수치·정도 강조": "같은 수치나 정도를 전하면서 크기를 강조하는 정도가 다릅니다.",
    "초점·빠진 내용": "같은 내용을 전하면서 앞세우거나 뺀 부분이 다릅니다.",
}
NS = uuid.UUID("6f1d8a52-3c1e-4c7a-9a43-5d2f0e7b9c11")


def norm(url: str) -> str:
    return (url or "").split("?")[0].replace("https://", "").replace("http://", "").rstrip("/")


def locate(text: str, hay: str):
    if hay.count(text) == 1:
        at = hay.find(text)
        return at, at + len(text), text
    squeezed = re.sub(r"\s+", "", text)
    if len(squeezed) >= 8:
        found = list(re.finditer(r"\s*".join(re.escape(ch) for ch in squeezed), hay))
        if len(found) == 1:
            return found[0].start(), found[0].end(), found[0].group(0)
    return None


def place(article, sentence: str, phrase: str):
    """(scope, stored sentence, marker) in the stored article; the marker widened until it occurs once."""
    for scope, hay in (("TITLE", article.title), ("BODY", article.body_text)):
        where = locate(sentence, hay)
        if not where:
            continue
        stored = where[2]
        at = stored.find(phrase)
        if at < 0:
            squeezed = re.sub(r"\s+", "", phrase)
            hit = re.search(r"\s*".join(re.escape(ch) for ch in squeezed), stored) if squeezed else None
            if not hit:
                return None
            at, phrase = hit.start(), hit.group(0)
        span = _widen(stored, at, at + len(phrase))
        return (scope, stored, stored[span[0]:span[1]]) if span else None
    return None


def findings_for(folder: Path, by_url: dict, Article, SharedProposition):
    """New findings (unsaved dicts) for one event, the articles they belong to, and counts."""
    m = json.loads((folder / "matrix.json").read_text(encoding="utf-8"))
    data = json.loads((folder / "expand_compare2.json").read_text(encoding="utf-8"))
    pairs = json.loads((folder / "direct_ag.json").read_text(encoding="utf-8"))
    ip = folder / "issue_positions.json"
    table = json.loads(ip.read_text(encoding="utf-8")) if ip.exists() else m.get("issues", [])
    # the cluster holding most of the event's articles; an article stored only elsewhere takes no part
    hits = {f"A{k}": by_url.get(norm(a["url"]), []) for k, a in enumerate(m["articles"])}
    votes = Counter(x.story_cluster_id for xs in hits.values() for x in xs)
    if not votes:
        return None, [], Counter(missing=len(hits)), []
    cid = votes.most_common(1)[0][0]
    arts = {k: next((x for x in xs if x.story_cluster_id == cid), None) for k, xs in hits.items()}
    cluster = next(a for a in arts.values() if a).story_cluster
    labels = {g["id"]: (g.get("question") or g["label"]) for g in table}
    labels.update({f["id"]: f["label"] for f in m.get("facts", [])})
    explain = {}
    for p in pairs:
        explain[(p["left"], p["source_text"], p["target"])] = p["explanation"]
        explain[(p["target"], p["target_text"], p["left"])] = p["explanation"]
    stats, out, spans = Counter(), [], {}
    order = sorted(data["highlights"], key=lambda h: (h["article"], h["sentence"] not in (
        arts[h["article"]].title if arts[h["article"]] else "")))
    for h in order:
        own = arts[h["article"]]
        if not h["shown"] or own is None:
            continue
        src = place(own, h["sentence"], h["phrase"])
        if not src:
            stats["unplaced highlight"] += 1
            continue
        scope, sentence, marker = src
        hay = own.title if scope == "TITLE" else own.body_text
        s0 = locate(sentence, hay)[0]
        m0 = s0 + sentence.find(marker)
        taken = spans.setdefault((own.id, scope), [])
        if any(m0 < e and s < m0 + len(marker) for s, e in taken):
            stats["overlapping highlight"] += 1
            continue
        comps, codes, first_expl, seen = [], [], None, set()
        for i in h["shown"]:  # every comparison kept and passed by qc_check.py
            c = h["candidates"][i]
            target = arts[c["article"]]
            if target is None:
                stats["target outside the cluster"] += 1
                continue
            phrase = c.get("paired_phrase") if c["source"] == "direct" else c["b_phrase"]
            tgt = place(target, c["sentence"], phrase or "") if phrase else None
            if not tgt or (target.id, tgt[0], tgt[1]) in seen:
                stats["unplaced comparison"] += 1
                continue
            seen.add((target.id, tgt[0], tgt[1]))
            if c["source"] == "direct":
                summary = explain.get((h["article"], h["phrase"], c["article"])) or SUMMARY[c["kind"]]
                code = c.get("code")
                first_expl = first_expl or summary
            else:
                summary = SUMMARY[c["kind"]]
                code = CODE[c["kind"]]
            if code and code not in codes:
                codes.append(code)
            comps.append({"target": target, "scope": tgt[0], "sentence": tgt[1], "marker": tgt[2],
                          "summary": summary, "index": i, "tone": c.get("tone") or ""})
        if not comps:
            stats["no comparison left"] += 1
            continue
        taken.append((m0, m0 + len(marker)))
        group = h["group"] if h["group"] in labels else "EVENT"
        placed = {c["index"] for c in comps}
        out.append({"event": f"{folder.parent.name}/{folder.name}", "article": own, "scope": scope, "sentence": sentence, "marker": marker,
                    "categories": sorted(codes) or ["E"], "explanation": first_expl or comps[0]["summary"],
                    "proposition": labels.get(group, m["event"]), "comparisons": comps, "tone": h.get("tone") or "",
                    "siblings": [p for p in h.get("siblings", []) if set(p) <= placed]})
        stats["findings"] += 1
        stats["comparisons"] += len(comps)
    stats["articles outside the cluster"] += sum(1 for a in arts.values() if a is None)
    return cluster, [a for a in arts.values() if a], stats, out


def backup(articles) -> dict:
    from server.models import ExpressionFinding, FindingComparison, SharedProposition
    ids = [a.id for a in articles]
    clusters = {a.story_cluster_id for a in articles}
    f = ExpressionFinding.objects.filter(article_id__in=ids)
    return {"articles": [str(i) for i in ids], "clusters": [str(c) for c in clusters],
            "propositions": json.loads(serializers.serialize("json", SharedProposition.objects.filter(
                story_cluster_id__in=clusters))),
            "findings": json.loads(serializers.serialize("json", f)),
            "comparisons": json.loads(serializers.serialize("json", FindingComparison.objects.filter(
                expression_finding__in=f)))}


def restore(saved: dict) -> None:
    from server.models import ExpressionFinding, SharedProposition
    with transaction.atomic():
        ExpressionFinding.objects.filter(article_id__in=saved["articles"]).delete()
        SharedProposition.objects.filter(story_cluster_id__in=saved["clusters"]).delete()
        for kind in ("propositions", "findings", "comparisons"):
            for obj in serializers.deserialize("json", json.dumps(saved[kind])):
                obj.save()


def at(article, scope: str, sentence: str, marker: str) -> dict:
    """A placed wording as offsets in the stored title or body."""
    hay = article.title if scope == "TITLE" else article.body_text
    s0 = locate(sentence, hay)[0]
    k0 = s0 + sentence.find(marker)
    return {"article": str(article.id), "publisher": article.publisher.name_ko, "scope": scope,
            "sentence": [s0, s0 + len(sentence)], "sentence_text": sentence, "marker": [k0, k0 + len(marker)],
            "marker_text": marker, "owner": "REPORTER", "speaker": None}


def links_and_tones(plans) -> dict:
    """After patch and mirror: same-fact sibling links both ways, then the tone of every placed wording."""
    from server import comparison_links as CL
    from server.analysis.staged.wording import sibling_summary
    links, tones = [], {}
    for _, _, _, out in plans:
        for f in out:
            own = at(f["article"], f["scope"], f["sentence"], f["marker"])
            tones.setdefault((own["article"], own["scope"], *own["marker"]), f["tone"])
            sides = {}
            for c in f["comparisons"]:
                sides[c["index"]] = side = at(c["target"], c["scope"], c["sentence"], c["marker"])
                tones.setdefault((side["article"], side["scope"], *side["marker"]), c["tone"])
            tone_of = {c["index"]: c["tone"] for c in f["comparisons"]}
            for i, j in f["siblings"]:
                a, b = sides[i], sides[j]
                links.append({"a": a, "b": b, "summary": sibling_summary(
                    {"publisher": a["publisher"], "phrase": a["marker_text"], "tone": tone_of[i]},
                    {"publisher": b["publisher"], "phrase": b["marker_text"], "tone": tone_of[j]})})
    plan = CL.sibling_rows(links)
    CL.apply_rows(plan["rows"])
    labels, cache = {}, CL.preload({k[0] for k in tones})  # findings unchanged since: one read
    for (article, scope, s, e), tone in tones.items():
        finding, _ = CL.finding_at(article, scope, s, e, cache=cache)
        if finding is not None and tone and str(finding.id) not in labels:
            labels[str(finding.id)] = tone
    previous, written = CL.apply_tones(labels)
    return {"sibling_rows": [r["id"] for r in plan["rows"]], "skipped": plan["skipped"], "tones_before": previous,
            "tones_written": written}


def patch(plans) -> Counter:
    """One transaction: one delete, one read of the propositions, then bulk inserts (checks run in memory)."""
    from mirror_links import check
    from server.models import ExpressionFinding, FindingComparison, SharedProposition
    total = Counter()
    new_props, new_findings, new_comps = [], [], []
    with transaction.atomic():
        # every event's articles first, so an article shared by two events keeps what both give it
        ExpressionFinding.objects.filter(article__in=[a for p in plans for a in p[1]]).delete()
        stored = {}
        for p in SharedProposition.objects.filter(story_cluster__in={p[0] for p in plans}).order_by("created_at", "id"):
            stored.setdefault((p.story_cluster_id, p.normalized_proposition), p)
        for cluster, articles, stats, out in plans:
            for n, f in enumerate(out):
                prop = stored.get((cluster.id, f["proposition"]))
                if prop is None:
                    prop = SharedProposition(id=uuid.uuid5(NS, f"prop:{cluster.id}:{f['proposition']}"),
                                             story_cluster=cluster, normalized_proposition=f["proposition"],
                                             comparison_overview="")
                    check(prop)
                    stored[(cluster.id, f["proposition"])] = prop
                    new_props.append(prop)
                hay = f["article"].title if f["scope"] == "TITLE" else f["article"].body_text
                s0 = locate(f["sentence"], hay)[0]
                m0 = s0 + f["sentence"].find(f["marker"])
                finding = ExpressionFinding(
                    id=uuid.uuid5(NS, f"finding:{f['event']}:{n}"), article=f["article"], source_scope=f["scope"],
                    source_sentence_start=s0, source_sentence_end=s0 + len(f["sentence"]),
                    source_sentence_text=f["sentence"], marker_start=m0, marker_end=m0 + len(f["marker"]),
                    marker_text=f["marker"], categories=f["categories"], explanation=f["explanation"],
                    display_order=n, shared_proposition=prop)
                check(finding)
                new_findings.append(finding)
                for rank, c in enumerate(f["comparisons"]):
                    thay = c["target"].title if c["scope"] == "TITLE" else c["target"].body_text
                    t0 = locate(c["sentence"], thay)[0]
                    k0 = t0 + c["sentence"].find(c["marker"])
                    comp = FindingComparison(
                        id=uuid.uuid5(NS, f"comparison:{f['event']}:{n}:{rank}"), expression_finding=finding,
                        target_article=c["target"], target_scope=c["scope"], target_sentence_start=t0,
                        target_sentence_end=t0 + len(c["sentence"]), target_sentence_text=c["sentence"],
                        target_marker_start=k0, target_marker_end=k0 + len(c["marker"]),
                        target_marker_text=c["marker"], target_owner="REPORTER", target_speaker_label=None,
                        comparison_summary=c["summary"], display_rank=rank)
                    check(comp)
                    new_comps.append(comp)
            total.update(stats)
        SharedProposition.objects.bulk_create(new_props, batch_size=500)
        ExpressionFinding.objects.bulk_create(new_findings, batch_size=500)
        FindingComparison.objects.bulk_create(new_comps, batch_size=500)
    return total


def plan_all():
    from server.models import Article, SharedProposition
    by_url = {}
    for a in Article.objects.select_related("story_cluster", "publisher").only(
            "id", "canonical_url", "title", "body_text", "story_cluster", "publisher__name_ko"):
        by_url.setdefault(norm(a.canonical_url), []).append(a)
    plans, skipped = [], []
    for folder in FOLDERS:
        r = findings_for(folder, by_url, Article, SharedProposition)
        if r[0] is None:
            skipped.append(f"{folder.parent.name}/{folder.name} ({r[2]['missing']} articles not stored)")
        else:
            plans.append(r)
    return plans, skipped


def snapshot(articles) -> dict:
    """What the API shows: per article the findings and comparison counts (one payload per article: rehearse only)."""
    from server.news_queries import article_analysis_payload
    out = {}
    for a in articles:
        p = article_analysis_payload(a)
        out[str(a.id)] = [(f.get("marker_text"), len(f.get("comparison_articles") or [])) for f in p["findings"]]
    return out


def counts(articles) -> dict:
    """The same shape from stored rows in one query (publishers compared per highlight), for apply's statistics."""
    from django.db.models import Count
    from server.models import ExpressionFinding
    out = {str(a.id): [] for a in articles}
    for article_id, marker, n in ExpressionFinding.objects.filter(article__in=articles).annotate(
            n=Count("comparisons__target_article__publisher", distinct=True)).values_list("article_id", "marker_text",
                                                                                          "n"):
        out[str(article_id)].append((marker, n))
    return out


if MODE == "rehearse":
    connection.creation.create_test_db(verbosity=0)
    from server.news_import import dataset_digest, import_dataset
    for path in BATCHES:
        ds = json.loads(path.read_text(encoding="utf-8"))
        import_dataset(ds, dataset_hash=dataset_digest(ds))

if MODE in ("rehearse", "apply"):
    plans, skipped = plan_all()
    articles = [a for p in plans for a in p[1]]
    saved = backup(articles)
    BACKUP.write_text(json.dumps(saved, ensure_ascii=False), encoding="utf-8")
    view = snapshot if MODE == "rehearse" else counts
    before = view(articles)
    print(f"events {len(plans)} | skipped {len(skipped)} {skipped} | backup: findings {len(saved['findings'])}, "
          f"comparisons {len(saved['comparisons'])}")
    total = patch(plans)
    # every comparison goes both ways: the compared words get a highlight that compares back (mirror_links.py)
    from mirror_links import mirror
    mstats, inserted = mirror([a.id for a in articles])
    BACKUP.with_name(BACKUP.stem + "_mirror_journal.json").write_text(json.dumps(inserted), encoding="utf-8")
    print(f"mirrored: {dict(mstats)}")
    journal = links_and_tones(plans)
    BACKUP.with_name(BACKUP.stem + "_links_journal.json").write_text(json.dumps(journal, ensure_ascii=False),
                                                                     encoding="utf-8")
    print(f"same-fact links: {len(journal['sibling_rows'])} rows, skipped {journal['skipped']} | "
          f"tones: {journal['tones_written']}")
    after = view(articles)
    shown = Counter(len(v) for v in after.values())
    per = Counter(min(n, 6) for v in after.values() for _, n in v)
    print(f"patched: {dict(total)}")
    print(f"API: highlights per article {sum(len(v) for v in after.values()) / len(after):.2f} (before "
          f"{sum(len(v) for v in before.values()) / len(before):.2f}) | comparisons per highlight {dict(sorted(per.items()))}"
          f" | articles with none {shown[0]}")
    if MODE == "rehearse":
        from server.comparison_links import restore_tones
        restore(saved)
        restore_tones(journal["tones_before"])
        print("restore check:", "identical" if snapshot(articles) == before else "DIFFERENT")
elif MODE == "restore":
    from server.comparison_links import delete_rows, restore_tones
    links = BACKUP.with_name(BACKUP.stem + "_links_journal.json")
    if links.exists():
        journal = json.loads(links.read_text(encoding="utf-8"))
        delete_rows(journal["sibling_rows"])
        restore_tones(journal["tones_before"])
    restore(json.loads(BACKUP.read_text(encoding="utf-8")))
    print("restored", BACKUP, "(mirror links: mirror_links.py undo <backup>_mirror_journal.json --yes)")
