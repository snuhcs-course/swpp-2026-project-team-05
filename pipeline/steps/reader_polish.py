"""What the reader sees after `patch`, done as on 2026-12-06 for every article already in the database: check that
each comparison is about the same content, relabel the wording tones as a reader feels them, and group the wordings
of each highlight into a 기준 and message groups (frame_context["wording_groups"], server/wording_groups.py).

Every step reads or writes files in one work folder <work>; the model steps reuse answers already there.

  reader_polish.py items <work> <batch>|all     DATABASE_URL (read): every visible article of the batch (or of the
                                                whole database) with highlights -> <work>/items.json, one row per
                                                comparison page as the API serves it
  reader_polish.py pairs <model> <work>         model: same content? (and owner / felt / marker) per row ->
                                                pair_judge.json; rows judged "다른 사실" -> pair_review.json with
                                                "drop": false for a person to read and set
  reader_polish.py pair-review <model> <work>   model, as the person did: "drop" only where B is really other
                                                content (pipeline/prompts/pair_review.md)
  reader_polish.py drop-pairs <work> --yes     DATABASE_URL: deletes the rows marked "drop": true (both directions)
                                                and highlights left without a comparison; backup pairs_backup.json
                                                (restore: python manage.py loaddata <work>/pairs_backup.json)
  reader_polish.py tones <model> <work>         model, one call per few highlights: every wording of a highlight
                                                labelled together (pipeline/prompts/tone_reader.md) -> tone_sets.json;
                                                the changes against the stored tone -> tone_review.json ("keep": true
                                                keeps the stored tone)
  reader_polish.py tone-review <model> <work>   model, as the person did: the final tone of every change; the
                                                stored tone is kept when the model returns it (prompts/tone_review.md)
  reader_polish.py versions <model> <work>     model: same-way wordings -> versions, the plainest as 기준
                                                (pipeline/prompts/wording_versions.md) -> versions.json
  reader_polish.py messages <model> <work>      model, one call per article: the other versions grouped by what they
                                                want to say, headline + stance (pipeline/prompts/wording_message.md)
                                                -> messages.json
  reader_polish.py write <work> --yes           DATABASE_URL: tones and groups into frame_context, after a backup
                                                (write_backup.json), then checks what the API serves
  reader_polish.py restore <work> --yes         DATABASE_URL: puts the backed-up tones and groups back
"""
import json
import os
import sys
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

PIPELINE = Path(__file__).resolve().parent.parent
REPO = PIPELINE.parent
PROMPTS = PIPELINE / "prompts"
sys.path[:0] = [str(PIPELINE), str(REPO)]
sys.stdout.reconfigure(encoding="utf-8")
STANCE = {"비판·우려": "AGAINST", "옹호·기대": "FAVOR", "중립": "NONE"}


def load(work: Path, name: str, default=None):
    path = work / name
    if path.exists():
        return json.loads(path.read_text(encoding="utf-8"))
    if default is None:
        sys.exit(f"{path} is missing: run the earlier step first")
    return default


def save(work: Path, name: str, data) -> None:
    (work / name).write_text(json.dumps(data, ensure_ascii=False, indent=0), encoding="utf-8")


def django_setup() -> None:
    os.environ.setdefault("DJANGO_SETTINGS_MODULE", "server.settings")
    import django
    django.setup()


def by_finding(rows: list) -> dict:
    out = defaultdict(list)
    for i, r in enumerate(rows):
        out[r["finding"]].append(i)
    return out


def ask_all(batches: list, ask_one, work: Path, out_name: str, done: dict) -> dict:
    """Runs ask_one over the batches 12 at a time, saving after each answer. A failed batch is left out and asked
    again on the next run of the step."""
    def safe(n, batch):
        try:
            return ask_one(n, batch)
        except Exception as e:  # noqa: BLE001
            print("batch", n, "failed:", e, flush=True)
            return {}

    with ThreadPoolExecutor(12) as ex:
        for got in ex.map(lambda nb: safe(*nb), enumerate(batches)):
            done.update(got)
            save(work, out_name, done)
    return done


# ---------------------------------------------------------------------------------------------------------------- items

def items(work: Path, batch: str) -> None:
    django_setup()
    from server.models import Article, ArticleVisibility, ExpressionFinding
    from server.news_queries import article_analysis_payload

    arts = Article.objects.filter(visibility=ArticleVisibility.VISIBLE, findings__isnull=False)
    if batch != "all":
        data = json.loads((PIPELINE / "econ_events" / f"event_issue_dataset_{batch}.json").read_text(encoding="utf-8"))
        urls = [a["canonical_url"] for c in data["clusters"] for a in c["articles"]]
        clusters = set(Article.objects.filter(canonical_url__in=urls).values_list("story_cluster_id", flat=True))
        arts = arts.filter(story_cluster_id__in=clusters - {None})
    rows, n = [], Counter()
    for a in arts.distinct().select_related("publisher", "story_cluster"):
        for f in article_analysis_payload(a)["findings"]:
            n["highlights"] += 1
            for c in f["comparison_articles"]:
                ev = [e for e in c["evidence"] if e["marker"]["text"].strip()]
                e = next((e for e in ev if e["scope"] == "BODY"), ev[0] if ev else None)
                if e is None:
                    continue
                start = e["sentence"]["start"] + e["marker"]["start_in_sentence"]
                end = e["sentence"]["start"] + e["marker"]["end_in_sentence"]
                rows.append({"article": str(a.id), "feed": a.is_feed_visible, "pub": a.publisher.name_ko,
                             "title": a.title, "finding": f["id"], "a_marker": f["source"]["marker"]["text"],
                             "a_sentence": f["source"]["sentence"]["text"], "a_tone": f.get("tone") or "",
                             "b_article": c["article_id"], "b_pub": c["publisher"]["name"], "b_tone": c.get("tone") or "",
                             "b_marker": e["marker"]["text"], "b_sentence": e["sentence"]["text"], "b_scope": e["scope"],
                             "b_span": [start, end]})
    # The compared wording's own highlight, as server/wording_tone.page_tones finds it: exact span, else the one overlap.
    spans = defaultdict(list)
    for f in ExpressionFinding.objects.filter(article_id__in={r["b_article"] for r in rows}).only(
            "id", "article_id", "source_scope", "marker_start", "marker_end"):
        spans[str(f.article_id)].append((f.source_scope, f.marker_start, f.marker_end, str(f.id)))
    for r in rows:
        (s, e), scope = r.pop("b_span"), r.pop("b_scope")
        here = [x for x in spans[r["b_article"]] if x[0] == scope and x[1] < e and s < x[2]]
        exact = [x for x in here if (x[1], x[2]) == (s, e)]
        match = exact[0] if exact else (here[0] if len(here) == 1 else None)
        r["b_finding"] = match[3] if match else None
    work.mkdir(parents=True, exist_ok=True)
    save(work, "items.json", rows)
    print("articles", arts.distinct().count(), dict(n), "comparison rows", len(rows),
          "highlights with comparisons", len({r["finding"] for r in rows}))


# ---------------------------------------------------------------------------------------------------------------- pairs

def pairs(model: str, work: Path) -> None:
    import llm_client as L
    rows = load(work, "items.json")
    brief = (PROMPTS / "pair_check.md").read_text(encoding="utf-8")
    lab = {"fact": ["같은 사실", "다른 사실"], "owner": ["같음", "다름"], "felt": ["느껴짐", "거의 같음"],
           "marker": ["담음", "못 담음"]}
    item = {"type": "object", "additionalProperties": False, "required": ["id", *lab, "reason"],
            "properties": {"id": {"type": "string"}, **{k: {"type": "string", "enum": v} for k, v in lab.items()},
                           "reason": {"type": "string"}}}
    schema = {"type": "object", "additionalProperties": False, "required": ["items"],
              "properties": {"items": {"type": "array", "items": item}}}
    done = load(work, "pair_judge.json", {})
    groups = defaultdict(list)
    for i, r in enumerate(rows):
        if str(i) not in done:
            groups[r["finding"]].append(i)
    fids = list(groups)

    def ask_one(n, fs):
        parts = []
        for f in fs:
            a = rows[groups[f][0]]
            lines = [f"## 하이라이트 [{a['pub']}] 기사 «{a['title']}»", f"A 문장: {a['a_sentence']}",
                     f"A 표시 구절: «{a['a_marker']}»"]
            for i in groups[f]:
                r = rows[i]
                lines.append(f"- id {i} [{r['b_pub']}] B 문장: {r['b_sentence']}\n  B 표시 구절: «{r['b_marker']}»")
            parts.append("\n".join(lines))
        ans = L.ask(work / "llm", f"pairs-{n}", brief + "\n\n# 비교들\n\n" + "\n\n".join(parts), schema, model, "medium")
        return {x["id"]: x for x in ans.get("items", [])}

    done = ask_all([fids[k:k + 5] for k in range(0, len(fids), 5)], ask_one, work, "pair_judge.json", done)
    old = {(x["finding"], x["b_article"], x["b_marker"]): x for x in load(work, "pair_review.json", [])}
    review = []
    for i, r in enumerate(rows):
        v = done.get(str(i))
        if v and v["fact"] == "다른 사실":
            key = (r["finding"], r["b_article"], r["b_marker"])
            review.append({"row": i, "finding": r["finding"], "b_article": r["b_article"], "a_pub": r["pub"],
                           "a_marker": r["a_marker"], "a_sentence": r["a_sentence"], "b_pub": r["b_pub"],
                           "b_marker": r["b_marker"], "b_sentence": r["b_sentence"], "reason": v["reason"], "drop": False,
                           **{k: w for k, w in old.get(key, {}).items() if k in ("drop", "review", "review_reason")}})
    save(work, "pair_review.json", review)
    print("judged", len(done), "of", len(rows), "| 다른 사실", len(review),
          "-> read pair_review.json and set \"drop\": true only where B is really other content")


def pair_review(model: str, work: Path) -> None:
    """The person's reading of pair_review.json, done by the model (pipeline/prompts/pair_review.md): "drop" only
    when B is really other content. Entries already reviewed are not asked again."""
    import llm_client as L
    review = load(work, "pair_review.json")
    brief = (PROMPTS / "pair_review.md").read_text(encoding="utf-8")
    item = {"type": "object", "additionalProperties": False, "required": ["id", "verdict", "reason"],
            "properties": {"id": {"type": "string"}, "reason": {"type": "string"},
                           "verdict": {"type": "string", "enum": ["다른 내용", "같은 쟁점의 다른 측면", "같은 내용"]}}}
    schema = {"type": "object", "additionalProperties": False, "required": ["items"],
              "properties": {"items": {"type": "array", "items": item}}}
    todo = [str(k) for k, x in enumerate(review) if "review" not in x]

    def ask_one(n, ids):
        parts = [f"- id {k} [{review[int(k)]['a_pub']}] A 문장: {review[int(k)]['a_sentence']}\n"
                 f"  A 표현: «{review[int(k)]['a_marker']}»\n"
                 f"  [{review[int(k)]['b_pub']}] B 문장: {review[int(k)]['b_sentence']}\n"
                 f"  B 표현: «{review[int(k)]['b_marker']}»" for k in ids]
        ans = L.ask(work / "llm", f"pair_review-{n}", brief + "\n\n# 비교들\n\n" + "\n".join(parts), schema, model, "medium")
        return {x["id"]: x for x in ans.get("items", []) if x["id"] in ids}

    got = ask_all([todo[k:k + 20] for k in range(0, len(todo), 20)], ask_one, work, "pair_review_answers.json",
                  load(work, "pair_review_answers.json", {}))
    for k, x in enumerate(review):
        a = got.get(str(k))
        if a and "review" not in x:
            x.update(review=a["verdict"], review_reason=a["reason"], drop=a["verdict"] == "다른 내용")
    save(work, "pair_review.json", review)
    print("reviewed", sum("review" in x for x in review), "of", len(review), "| to drop", sum(x["drop"] for x in review))


def drop_pairs(work: Path) -> None:
    django_setup()
    from django.core import serializers
    from django.db import transaction
    from server.models import ExpressionFinding, FindingComparison

    review = [x for x in load(work, "pair_review.json") if x["drop"]]
    ids = []
    for x in review:
        f = ExpressionFinding.objects.filter(id=x["finding"]).first()
        if f is None:
            continue
        ids += FindingComparison.objects.filter(expression_finding_id=f.id, target_article_id=x["b_article"],
                                                target_marker_text=x["b_marker"]).values_list("id", flat=True)
        ids += FindingComparison.objects.filter(expression_finding__article_id=x["b_article"],
                                                expression_finding__marker_text=x["b_marker"],
                                                target_article_id=f.article_id,
                                                target_marker_text=f.marker_text).values_list("id", flat=True)
    ids = list(dict.fromkeys(ids))
    rows = FindingComparison.objects.filter(id__in=ids)
    touched = set(rows.values_list("expression_finding_id", flat=True))
    empty = ExpressionFinding.objects.filter(id__in=[
        fid for fid in touched if not FindingComparison.objects.filter(expression_finding_id=fid).exclude(id__in=ids).exists()])
    print("marked", len(review), "comparison rows", len(ids), "highlights left empty", empty.count())
    backup = work / "pairs_backup.json"
    backup.write_text(serializers.serialize("json", list(empty) + list(rows), ensure_ascii=False), encoding="utf-8")
    with transaction.atomic():
        print("deleted", rows.delete(), empty.delete())
    print("backup", backup, "(restore: python manage.py loaddata <backup>)")


# ---------------------------------------------------------------------------------------------------------------- tones

def tones(model: str, work: Path) -> None:
    import llm_client as L
    rows = load(work, "items.json")
    brief = (PROMPTS / "tone_reader.md").read_text(encoding="utf-8")
    item = {"type": "object", "additionalProperties": False, "required": ["id", "tone", "about", "why"],
            "properties": {"id": {"type": "string"}, "tone": {"type": "string", "enum": ["POS", "FACT", "NEG"]},
                           "about": {"type": "string"}, "why": {"type": "string"}}}
    schema = {"type": "object", "additionalProperties": False, "required": ["sets"], "properties": {"sets": {
        "type": "array", "items": {"type": "object", "additionalProperties": False, "required": ["finding", "items"],
                                   "properties": {"finding": {"type": "string"}, "items": {"type": "array", "items": item}}}}}}
    groups = by_finding(rows)
    done = load(work, "tone_sets.json", {})
    fids = [f for f in groups if f not in done]

    def ask_one(n, fs):
        parts = []
        for f in fs:
            a = rows[groups[f][0]]
            lines = [f"## finding {f}", f"- id A [{a['pub']}] 문장: {a['a_sentence']}\n  표현: [[{a['a_marker']}]]"]
            for i in groups[f]:
                r = rows[i]
                lines.append(f"- id {i} [{r['b_pub']}] 문장: {r['b_sentence']}\n  표현: [[{r['b_marker']}]]")
            parts.append("\n".join(lines))
        ans = L.ask(work / "llm", f"tones-{n}", brief + "\n\n# 하이라이트들\n\n" + "\n\n".join(parts), schema, model, "medium")
        return {s["finding"]: {x["id"]: x for x in s["items"]} for s in ans.get("sets", []) if s["finding"] in fs}

    done = ask_all([fids[k:k + 5] for k in range(0, len(fids), 5)], ask_one, work, "tone_sets.json", done)
    # One tone per highlighted wording (article + its own highlight): the most common label over the highlights it
    # appears in. Wordings with no highlight of their own carry no tone.
    labels, info = defaultdict(list), {}
    for i, r in enumerate(rows):
        got = done.get(r["finding"], {})
        for wid, art, fid, pub, mk, tone in (("A", r["article"], r["finding"], r["pub"], r["a_marker"], r["a_tone"]),
                                             (str(i), r["b_article"], r["b_finding"], r["b_pub"], r["b_marker"], r["b_tone"])):
            if fid is None:
                continue
            info.setdefault((art, fid), {"article": art, "finding": fid, "pub": pub, "marker": mk, "stored": tone})
            if got.get(wid):
                labels[(art, fid)].append((got[wid]["tone"], got[wid]["why"]))
    old = {(x["article"], x["finding"]): x for x in load(work, "tone_review.json", [])}
    review = []
    for k, v in labels.items():
        new = Counter(t for t, _ in v).most_common(1)[0][0]
        if new != info[k]["stored"]:
            prior = old.get(k, {})
            review.append({**info[k], "new": new, "why": v[0][1], "keep": False,
                           **({x: prior[x] for x in ("new", "keep", "reviewed") if x in prior} if "reviewed" in prior
                              else {"keep": prior.get("keep", False)})})
    save(work, "tone_review.json", review)
    print("highlights", len(done), "of", len(groups), "| wordings", len(labels), "changed", len(review),
          dict(Counter(f"{x['stored'] or '-'}->{x['new']}" for x in review)),
          "-> read tone_review.json; \"keep\": true keeps the stored tone")


def tone_review(model: str, work: Path) -> None:
    """The person's reading of tone_review.json, done by the model (tone_reader.md + tone_review.md): the final tone
    of every changed wording; the stored one is kept ("keep": true) when the model returns it."""
    import llm_client as L
    review = load(work, "tone_review.json")
    brief = (PROMPTS / "tone_reader.md").read_text(encoding="utf-8") + "\n\n" + \
        (PROMPTS / "tone_review.md").read_text(encoding="utf-8")
    rows = load(work, "items.json")
    sentence = {}
    for r in rows:
        sentence.setdefault((r["article"], r["finding"]), r["a_sentence"])
        if r["b_finding"]:
            sentence.setdefault((r["b_article"], r["b_finding"]), r["b_sentence"])
    item = {"type": "object", "additionalProperties": False, "required": ["id", "tone", "why"],
            "properties": {"id": {"type": "string"}, "tone": {"type": "string", "enum": ["POS", "FACT", "NEG"]},
                           "why": {"type": "string"}}}
    schema = {"type": "object", "additionalProperties": False, "required": ["items"],
              "properties": {"items": {"type": "array", "items": item}}}
    todo = [str(k) for k, x in enumerate(review) if "reviewed" not in x]

    def ask_one(n, ids):
        parts = []
        for k in ids:
            x = review[int(k)]
            parts.append(f"- id {k} [{x['pub']}] 문장: {sentence.get((x['article'], x['finding']), '')}\n"
                         f"  표현: [[{x['marker']}]]  stored: {x['stored'] or '-'}  new: {x['new']} ({x['why']})")
        ans = L.ask(work / "llm", f"tone_review-{n}", brief + "\n\n# 표현들\n\n" + "\n".join(parts), schema, model, "medium")
        return {x["id"]: x for x in ans.get("items", []) if x["id"] in ids}

    got = ask_all([todo[k:k + 20] for k in range(0, len(todo), 20)], ask_one, work, "tone_review_answers.json",
                  load(work, "tone_review_answers.json", {}))
    for k, x in enumerate(review):
        a = got.get(str(k))
        if a and "reviewed" not in x:
            x["reviewed"] = a["why"]
            if a["tone"] == x["stored"]:
                x["keep"] = True
            else:
                x["new"], x["keep"] = a["tone"], False
    save(work, "tone_review.json", review)
    print("reviewed", sum("reviewed" in x for x in review), "of", len(review), "| kept stored", sum(x["keep"] for x in review))


# ------------------------------------------------------------------------------------------------------------- versions

def versions(model: str, work: Path) -> None:
    import llm_client as L
    rows = load(work, "items.json")
    brief = (PROMPTS / "wording_versions.md").read_text(encoding="utf-8")
    kinds = ["단어 선택", "확실성", "덧붙인 정보·해석"]
    ver = {"type": "object", "additionalProperties": False, "required": ["ids", "base", "kinds", "diff"],
           "properties": {"ids": {"type": "array", "items": {"type": "string"}}, "base": {"type": "boolean"},
                          "kinds": {"type": "array", "items": {"type": "string", "enum": kinds}}, "diff": {"type": "string"}}}
    schema = {"type": "object", "additionalProperties": False, "required": ["sets"], "properties": {"sets": {
        "type": "array", "items": {"type": "object", "additionalProperties": False, "required": ["finding", "versions"],
                                   "properties": {"finding": {"type": "string"}, "versions": {"type": "array", "items": ver}}}}}}
    groups = by_finding(rows)
    done = load(work, "versions.json", {})
    fids = [f for f in groups if f not in done]

    def ask_one(n, fs):
        parts = []
        for f in fs:
            a = rows[groups[f][0]]
            lines = [f"## finding {f}", f"- id A [{a['pub']}] 문장: {a['a_sentence']}\n  표현: [[{a['a_marker']}]]"]
            for i in groups[f]:
                r = rows[i]
                lines.append(f"- id {i} [{r['b_pub']}] 문장: {r['b_sentence']}\n  표현: [[{r['b_marker']}]]")
            parts.append("\n".join(lines))
        try:
            ans = L.ask(work / "llm", f"versions-{n}", brief + "\n\n# 하이라이트들\n\n" + "\n\n".join(parts), schema, model,
                        "medium")
        except Exception as e:  # a failed batch is asked again on the next run
            print("batch", n, "failed", e)
            return {}
        return {s["finding"]: s["versions"] for s in ans.get("sets", []) if s["finding"] in fs}

    done = ask_all([fids[k:k + 8] for k in range(0, len(fids), 8)], ask_one, work, "versions.json", done)
    print("highlights", len(done), "of", len(groups))


def messages(model: str, work: Path) -> None:
    import llm_client as L
    rows, vers = load(work, "items.json"), load(work, "versions.json")
    brief = (PROMPTS / "wording_message.md").read_text(encoding="utf-8")
    grp = {"type": "object", "additionalProperties": False, "required": ["ids", "headline", "stance"],
           "properties": {"ids": {"type": "array", "items": {"type": "string"}}, "headline": {"type": "string"},
                          "stance": {"type": "string", "enum": list(STANCE)}}}
    schema = {"type": "object", "additionalProperties": False, "required": ["sets"], "properties": {"sets": {
        "type": "array", "items": {"type": "object", "additionalProperties": False,
                                   "required": ["finding", "target", "groups"],
                                   "properties": {"finding": {"type": "string"}, "target": {"type": "string"},
                                                  "groups": {"type": "array", "items": grp}}}}}}
    groups = by_finding(rows)
    done = load(work, "messages.json", {})
    # Only highlights whose wordings differ (more than the 기준 version); one call per article, so every highlight
    # of an article is judged with one target rule.
    by_art = defaultdict(list)
    for f in groups:
        if f not in done and len(vers.get(f, [])) > 1:
            by_art[rows[groups[f][0]]["article"]].append(f)

    def wording(f, wid):
        r = rows[groups[f][0]] if wid == "A" else rows[int(wid)]
        return (r["pub"], r["a_marker"], r["a_sentence"]) if wid == "A" else (r["b_pub"], r["b_marker"], r["b_sentence"])

    def ask_one(n, fs):
        parts = []
        for f in fs:
            lines = [f"## finding {f}"]
            for v in vers[f]:
                lines.append("- 기준" if v["base"] else f"- 버전 id {v['ids'][0]} (차이: {', '.join(v['kinds'])} — {v['diff']})")
                for wid in v["ids"]:
                    pub, mk, sent = wording(f, wid)
                    lines.append(f"  · [{pub}] [[{mk}]] :: {sent}")
            parts.append("\n".join(lines))
        try:
            ans = L.ask(work / "llm", f"messages-{n}", brief + "\n\n# 하이라이트들\n\n" + "\n\n".join(parts), schema, model,
                        "medium")
        except Exception as e:
            print("batch", n, "failed", e)
            return {}
        return {s["finding"]: {"target": s["target"], "groups": s["groups"]} for s in ans.get("sets", []) if s["finding"] in fs}

    done = ask_all(list(by_art.values()), ask_one, work, "messages.json", done)
    print("highlights with groups", len(done), "| groups", sum(len(m["groups"]) for m in done.values()),
          dict(Counter(g["stance"] for m in done.values() for g in m["groups"])))


# ---------------------------------------------------------------------------------------------------------------- write

def group_plan(rows: list, vers: dict, msgs: dict) -> tuple[dict, Counter]:
    """article id -> {finding id: {target, base, groups}}; a highlight whose versions or groups do not cover every
    wording exactly once is left out."""
    groups, plan, problems = by_finding(rows), defaultdict(dict), Counter()
    for f, m in msgs.items():
        if f not in groups or f not in vers:
            problems["no rows or versions"] += 1
            continue
        every_id = sorted(x for v in vers[f] for x in v["ids"])
        nonbase = sorted(v["ids"][0] for v in vers[f] if not v["base"])
        if every_id != sorted(["A"] + [str(i) for i in groups[f]]) or sum(v["base"] for v in vers[f]) != 1 \
                or sorted(x for g in m["groups"] for x in g["ids"]) != nonbase:
            problems["bad partition (skipped)"] += 1
            continue
        art = rows[groups[f][0]]["article"]
        aid = lambda wid: art if wid == "A" else rows[int(wid)]["b_article"]  # noqa: E731
        by_id = {v["ids"][0]: v for v in vers[f]}
        base = next(v for v in vers[f] if v["base"])
        out = []
        for g in m["groups"]:
            vs = [[aid(w) for w in by_id[vid]["ids"]] for vid in g["ids"] if vid in by_id and not by_id[vid]["base"]]
            if vs:
                out.append({"headline": g["headline"].strip(), "stance": STANCE[g["stance"]], "versions": vs})
        plan[art][f] = {"target": m["target"], "base": [aid(w) for w in base["ids"]], "groups": out}
    return plan, problems


def write(work: Path) -> None:
    django_setup()
    from django.db import transaction
    from server.models import Article, ExpressionFinding
    from server.news_queries import article_analysis_payload

    rows = load(work, "items.json")
    tone_new = {(x["article"], x["finding"]): x["new"] for x in load(work, "tone_review.json") if not x["keep"]}
    plan, problems = group_plan(rows, load(work, "versions.json"), load(work, "messages.json"))
    owner = {str(k): str(v) for k, v in ExpressionFinding.objects.filter(
        id__in=[f for p in plan.values() for f in p] + [f for _, f in tone_new]).values_list("id", "article_id")}
    for a, p in plan.items():
        for f in list(p):
            if owner.get(f) != a:
                problems["highlight gone or moved"] += 1
                p.pop(f)
    tone_new = {k: v for k, v in tone_new.items() if owner.get(k[1]) == k[0]}
    ids = set(plan) | {a for a, _ in tone_new}
    arts = {str(a.id): a for a in Article.objects.filter(id__in=ids)}
    print("tones", len(tone_new), "| highlights with groups", sum(map(len, plan.values())), "groups",
          sum(len(e["groups"]) for p in plan.values() for e in p.values()), "| articles", len(arts), dict(problems))
    backup = work / "write_backup.json"
    save(work, "write_backup.json", {a: {k: (arts[a].frame_context or {}).get(k) for k in ("wording_tone", "wording_groups")}
                                     for a in arts})
    for a, art in arts.items():
        fc = art.frame_context or {}
        if a in plan:
            fc["wording_groups"] = plan[a]
        for (ta, f), tone in tone_new.items():
            if ta == a:
                fc.setdefault("wording_tone", {})[f] = tone
        art.frame_context = fc
    with transaction.atomic():
        Article.objects.bulk_update(list(arts.values()), ["frame_context"], batch_size=200)
    print("backup", backup)
    served, lost = Counter(), 0
    for a in Article.objects.filter(id__in=list(plan)).select_related("story_cluster"):
        for fd in article_analysis_payload(a)["findings"]:
            want = plan[str(a.id)].get(fd["id"])
            if want is None:
                continue
            got = fd["wording_groups"] or {"groups": []}
            served["highlights"] += fd["wording_groups"] is not None
            served["groups"] += len(got["groups"])
            lost += sum(len(v) for g in want["groups"] for v in g["versions"]) - \
                sum(len(v) for g in got["groups"] for v in g["versions"])
    print("served", dict(served), "articles dropped from groups", lost)


def restore(work: Path) -> None:
    django_setup()
    from django.db import transaction
    from server.models import Article

    saved = load(work, "write_backup.json")
    arts = list(Article.objects.filter(id__in=list(saved)))
    for art in arts:
        fc = art.frame_context or {}
        for k, v in saved[str(art.id)].items():
            if v is None:
                fc.pop(k, None)
            else:
                fc[k] = v
        art.frame_context = fc
    with transaction.atomic():
        Article.objects.bulk_update(arts, ["frame_context"], batch_size=200)
    print("restored", len(arts))


def main(argv: list) -> None:
    if len(argv) < 3:
        sys.exit(__doc__)
    cmd = argv[1]
    if cmd in ("drop-pairs", "write", "restore") and "--yes" not in argv:
        sys.exit(f"{cmd} writes to the database in DATABASE_URL: pass --yes")
    if cmd == "items":
        items(Path(argv[2]), argv[3])
    elif cmd in ("pairs", "pair-review", "tones", "tone-review", "versions", "messages"):
        {"pairs": pairs, "pair-review": pair_review, "tones": tones, "tone-review": tone_review, "versions": versions,
         "messages": messages}[cmd](argv[2], Path(argv[3]))
    elif cmd == "drop-pairs":
        drop_pairs(Path(argv[2]))
    elif cmd == "write":
        write(Path(argv[2]))
    elif cmd == "restore":
        restore(Path(argv[2]))
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv)
