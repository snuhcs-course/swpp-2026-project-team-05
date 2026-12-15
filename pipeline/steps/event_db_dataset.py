"""Events analysed with event_matrix.py as one news dataset (schema_version 1) for the team database, with the event
issue view (specs/features/event-issue-view.md).

Per event (folder with matrix.json, issue_positions.json, direct_ag.json, and for economy econ/out/lens_v3.json):
  articles     the analysed articles; an article the team database already holds (found in the dataset files it was
               imported from) keeps its stored title and body, so the import does not reject it, and every sentence
               and phrase is located again in that text; the cluster's other stored articles stay in the cluster,
               out of the feed, without analysis
  feed         one article per event: the source when it has a comparison, else the article with the most
  frame        each article's frame, its own sentence, and what it puts in front in its headline and lead
               (issue_positions.py's fronts: its own position, the voices it quotes, or else the fact its headline
               adds, cut by code) (Article.frame_context); each position in the issue table names the speaker when
               it comes from quoted words
  issues       the issue table (StoryCluster.issue_table): issues with positions and outlets, facts, and inside each
               the reporter-wording pairs of direct_ag.py --reporter
  A-G          every pair stored on both articles as expression findings (one per marked phrase, every compared
               article a comparison), so both articles highlight it; the issue or fact is the shared proposition
  economy      the code-only economic lens of econ_event_lens.py (Article.economic_context), simple form
An existing event keeps its cluster key (the database's rule for adding to a topic); a new event gets a new key.

The dataset is checked by importing it into a fresh SQLite test database with the given server code and reading every
article's analysis through the API projection. No remote database is touched.

  event_db_dataset.py <server dir> <out file> [<events json>]
"""
import glob
import json
import os
import re
import sys
from pathlib import Path

server_dir, out_path = Path(sys.argv[1]), Path(sys.argv[2])
EVAL = Path(__file__).resolve().parent.parent
os.environ.pop("DATABASE_URL", None)  # never the remote database
os.environ["FRAMELESS_USE_SQLITE"] = "1"
os.environ.setdefault("DJANGO_SETTINGS_MODULE", "server.settings")
sys.path[:0] = [str(server_dir), str(EVAL), str(EVAL / "article")]
sys.stdout.reconfigure(encoding="utf-8")

import django  # noqa: E402

django.setup()
from server.analysis.staged.dataset import _publisher, _timestamp, _widen  # noqa: E402
from server.analysis.v2.article_input import prepare_article  # noqa: E402
from econ_lens import EVALUATED  # noqa: E402
from econ_pipeline import prep  # noqa: E402

E = EVAL / "econ_events"
EVENTS = [  # folder, category, new cluster key when the database has no cluster with its source
    (E / "ps_matrix2/p1_choo_acquittal", "POLITICS", "issues-choo-acquittal-2026-11-18"),
    (E / "ps_matrix2/p5_democracy_merit", "POLITICS", "issues-democracy-merit-2026-11-19"),
    (E / "ps_matrix3/p6_fabricated_indictment_bill", "POLITICS", None),
    (E / "ps_matrix2/p2_saemangeum_airport", "SOCIETY", "issues-saemangeum-airport-2026-11-18"),
    (E / "ps_matrix3/s1_seoul_metro_strike_vote", "SOCIETY", None),
    (E / "ps_matrix3/s2_daewoo_subcontract_union", "SOCIETY", None),
    (E / "ps_matrix3/e1_household_debt", "ECONOMY", None),
    (E / "ps_matrix3/e2_kdi_growth", "ECONOMY", None),
]
if len(sys.argv) > 3:  # an events file: [[folder, category, new cluster key or null], ...]
    EVENTS = [(Path(f), c, k) for f, c, k in json.loads(Path(sys.argv[3]).read_text(encoding="utf-8"))]
FRAME_KO = {"합법성·헌법·사법": "합법성·사법", "정책 처방·평가": "정책 평가"}
STANCE = {"우려": "CONCERN", "기대": "OPTIMISM", "제한적": "LIMITED", "관측": "OBSERVED"}
DIRECTION = {"up": "UP", "down": "DOWN", "swing": "SWING"}
ANALYSIS_VERSION = "event-issues-v1"
# Earlier dataset files whose cluster keys an article already stored keeps: the work folder, plus any folders listed in
# FRAMELESS_DATASET_DIRS (os.pathsep-separated).
DATASET_DIRS = [str(EVAL / "econ_events")] + [d for d in os.environ.get("FRAMELESS_DATASET_DIRS", "").split(os.pathsep) if d]


def norm(url: str) -> str:
    return (url or "").split("?")[0].replace("https://", "").replace("http://", "").rstrip("/")


def stored_index() -> dict:
    """canonical url -> (cluster key, cluster, article) from the dataset files the team database was built from;
    aligned files (publishers as stored) win."""
    files = [f for d in DATASET_DIRS for f in glob.glob(str(Path(d) / "**" / "*dataset*.json"), recursive=True)]
    files = sorted(set(files), key=lambda f: ("aligned" in f, "v6_opus_dataset" in f))  # later wins
    index = {}
    for f in files:
        if "event_issue" in f:
            continue
        try:
            data = json.loads(Path(f).read_text(encoding="utf-8"))
        except (OSError, ValueError):
            continue
        if not isinstance(data, dict):
            continue
        for c in data.get("clusters", []):
            for a in c.get("articles", []):
                if a.get("title") and a.get("body_text"):
                    index[norm(a.get("canonical_url"))] = (c["key"], c, a, Path(f).name)
    return index


def locate(text: str, hay: str):
    """(start, end, stored text) of a sentence in a stored text, exact or whitespace-insensitive, only when unique."""
    if hay.count(text) == 1:
        at = hay.find(text)
        return at, at + len(text), text
    squeezed = re.sub(r"\s+", "", text)
    if len(squeezed) >= 8:
        found = list(re.finditer(r"\s*".join(re.escape(ch) for ch in squeezed), hay))
        if len(found) == 1:
            return found[0].start(), found[0].end(), found[0].group(0)
    return None


def place(row: dict, sentence: str, phrase: str):
    """(scope, sentence text, marker text) in the stored article; the marker widened until it occurs once."""
    for scope, hay in (("TITLE", row["title"]), ("BODY", row["body_text"])):
        where = locate(sentence, hay)
        if not where:
            continue
        stored = where[2]
        at = stored.find(phrase)
        if at < 0:
            return None
        span = _widen(stored, at, at + len(phrase))
        return (scope, stored, stored[span[0]:span[1]]) if span else None
    return None


CLAUSE = re.compile(r"\s*(?:…|⋯|···|‥|\.\.\.)\s*")
WORD = re.compile(r"[가-힣A-Za-z0-9]{2,}")
QUOTES = "\"'“”‘’"


PARTICLE = tuple("도은는이가을를에의서")


def fact_phrase(title: str, others: list, event: str) -> str:
    """What a fact-only headline adds to the event, in its own words. Clauses that are someone's quoted words are
    skipped (a fact phrase is never a speaker's words); of the rest (split at …) the one the other headlines share
    least; a one-clause headline keeps its predicate: the part after the last comma, then its last three words, less
    a first word that only names the event's subject ('하청노조원')."""
    t = re.sub(r"\s*\[[^\]]*\]\s*", " ", title).strip()
    quoted = lambda c: len(c) > 2 and c[0] in QUOTES and c[-1] in QUOTES  # noqa: E731
    clauses = [c.strip() for c in CLAUSE.split(t) if c.strip() and not quoted(c.strip())]
    if not clauses:
        return ""
    words = lambda s: set(WORD.findall(s))  # noqa: E731
    if len(clauses) > 1:
        def shared(c):
            w = words(c)
            return sum(len(w & words(o)) / max(1, len(w)) for o in others) / max(1, len(others))
        clause = min(clauses, key=shared)
    else:
        clause = clauses[0]
        if ", " in clause and len(clause.rsplit(", ", 1)[1].split()) >= 2:
            clause = clause.rsplit(", ", 1)[1]
        tokens = list(re.finditer(r"\S+", clause))
        if len(tokens) > 3:
            tokens = tokens[-3:]
            first = tokens[0].group(0)
            subject = any(first == e or first.startswith(e) and not first.endswith(PARTICLE) for e in words(event))
            if subject:
                tokens = tokens[1:]
            clause = clause[tokens[0].start():]
    phrase = clause.strip()
    if quoted(phrase):  # a wrapping pair of quotation marks only; a quoted word inside stays whole
        phrase = phrase[1:-1].strip()
    return phrase if phrase and phrase in title else ""


def front_of(front: dict | None, row: dict, other_titles: list, event: str) -> dict | None:
    """The article's front for frame_context: its own position, its foregrounded voices (words found in its stored
    text), or the fact its headline adds."""
    if not front:
        return None
    if front["kind"] == "입장" and front["label"]:
        return {"kind": "position", "label": front["label"]}
    if front["kind"] == "목소리":
        voices = [v for v in front["voices"] if v["quote"] in row["title"] or v["quote"] in row["body_text"]]
        if voices:
            return {"kind": "voices", "voices": voices}
    phrase = fact_phrase(row["title"], other_titles, event)
    return {"kind": "fact", "phrase": phrase} if phrase else None


def explanation_tail(text: str) -> str:
    """'A «x» / B «y». 같은 행위를 …' -> '같은 행위를 …'"""
    return re.sub(r"^.*?«.*?»\s*/\s*.*?«.*?»\.\s*", "", text, count=1) or text


def economic_contexts(folder: Path, fetched: list, rows: list, keyword_fallback: str) -> dict:
    lens_file = folder / "econ" / "out" / "lens_v3.json"
    if not lens_file.exists():
        return {}
    lens = json.loads(lens_file.read_text(encoding="utf-8"))
    keyword = json.loads((lens_file.parent / "lens_simple.json").read_text(encoding="utf-8"))["event"]
    keyword = re.sub(r"^[^\w가-힣]+", "", keyword).strip()
    if len(keyword.split()) < 2:
        keyword = keyword_fallback
    out = {}
    for k, (a, row) in enumerate(zip(fetched, rows), 1):
        vs = lens["views"].get(f"E{k}") or []
        vs = vs[:1] + [v for v in vs[1:2] if v["stance"] in EVALUATED and v["stance"] != vs[0]["stance"]]
        by_sid = {r["sid"]: r for r in prep(a)}
        views = []
        for v in vs:
            r = by_sid.get(v["sid"])
            if not v["channels"] or not r or v["phrase"] not in r["text"]:
                continue
            scope, hay = ("TITLE", row["title"]) if v["sid"] == "T0" else ("BODY", row["body_text"])
            where = locate(r["text"], hay)
            if not where or v["phrase"] not in where[2]:
                continue
            views.append({"channels": v["channels"], "stance": STANCE[v["stance"]],
                          "direction": DIRECTION.get(v["direction"]), "phrase": v["phrase"],
                          "sentence": {"scope": scope, "start": where[0], "end": where[1], "text": where[2]}})
        if views:
            out[k - 1] = {"event": keyword, "views": views}
    return out


def build_event(folder: Path, category: str, new_key: str, index: dict, publishers: dict) -> dict:
    m = json.loads((folder / "matrix.json").read_text(encoding="utf-8"))
    pairs = json.loads((folder / "direct_ag.json").read_text(encoding="utf-8"))
    table_rows = json.loads((folder / "issue_positions.json").read_text(encoding="utf-8"))
    src_hit = index.get(norm(m["articles"][0]["url"]))
    key = src_hit[0] if src_hit else new_key
    old_cluster = src_hit[1] if src_hit else None
    notes = []
    fetched, rows = [], []
    for k, meta in enumerate(m["articles"]):
        a = prepare_article(meta["url"])
        fetched.append(a)
        hit = index.get(norm(meta["url"]))
        if hit and hit[0] != key:
            notes.append(f"{meta['publisher']} is stored in another cluster ({hit[0]}); the import moves it here")
        if hit:
            stored = hit[2]
            row = {"key": f"{key}-ev{k}", "publisher": stored["publisher"], "canonical_url": stored["canonical_url"],
                   "title": stored["title"], "body_text": stored["body_text"], "published_at": stored["published_at"]}
            if stored["publisher"] not in publishers:
                publishers[stored["publisher"]] = next((p for p in hit_publishers(hit) if p["code"] == stored["publisher"]), None) \
                    or publisher_row(stored["publisher"], index)
        else:
            code, name, host = _publisher({"url": meta["url"], "publisher": a.get("publisher") or meta["publisher"]})
            publishers.setdefault(code, {"code": code, "name_ko": name, "domain": host or "n.news.naver.com"})
            row = {"key": f"{key}-ev{k}", "publisher": code, "canonical_url": meta["url"],
                   "title": a["title"], "body_text": a["body"],
                   "published_at": _timestamp(a.get("published_at") or "", "2026-11-18T12:00:00+09:00")}
        row.update(category=category, visibility="VISIBLE", is_feed_visible=False)
        rows.append(row)
    # frames, and what each article puts in front (issue_positions.py's fronts; a fact phrase cut by code)
    fronts = {f["article"]: f for f in json.loads((folder / "fronts.json").read_text(encoding="utf-8"))}
    titles = [r["title"] for r in rows]
    for k, meta in enumerate(m["articles"]):
        context = {"frame": FRAME_KO.get(meta["frame"], meta["frame"])}
        sentence = meta.get("frame_sentence") or ""
        for scope, hay in (("TITLE", rows[k]["title"]), ("BODY", rows[k]["body_text"])):
            where = locate(sentence, hay) if sentence else None
            if where:
                context["sentence"] = {"scope": scope, "start": where[0], "end": where[1], "text": where[2]}
                break
        context["front"] = front_of(fronts.get(f"A{k}"), rows[k], [t for j, t in enumerate(titles) if j != k],
                                    m["event"])
        rows[k]["frame_context"] = context
    # A-G on both articles, one finding per marked phrase
    labels = {g["id"]: (g.get("question") or g["label"]) for g in table_rows}
    labels.update({f["id"]: f["label"] for f in m.get("facts", [])})
    findings, dropped = {}, 0
    wordings = {}
    for x in pairs:
        ka, kb = int(x["left"][1:]), int(x["target"][1:])
        a_side = place(rows[ka], x["source_sentence"], x["source_text"])
        b_side = place(rows[kb], x["target_sentence"], x["target_text"])
        if not a_side or not b_side:
            dropped += 1
            continue
        for (own, side), (other, oside) in (((ka, a_side), (kb, b_side)), ((kb, b_side), (ka, a_side))):
            f = findings.setdefault((own, side), {"codes": [], "explanations": [], "groups": [], "comparisons": {}})
            if x["code"] not in f["codes"]:
                f["codes"].append(x["code"])
            if x["explanation"] not in f["explanations"]:
                f["explanations"].append(x["explanation"])
            f["groups"].append(x["issue"])
            ckey = (other, oside[0], oside[1])  # one comparison per target sentence
            f["comparisons"].setdefault(ckey, {"target_article": rows[other]["key"], "target_scope": oside[0],
                                               "target_sentence_text": oside[1], "target_marker_text": oside[2],
                                               "target_owner": "REPORTER", "target_speaker_label": None,
                                               "comparison_summary": x["explanation"]})
        if x["issue"] in labels:
            wordings.setdefault(x["issue"], []).append({
                "left": {"article": rows[ka]["key"], "phrase": x["source_text"].strip(" .,")},
                "right": {"article": rows[kb]["key"], "phrase": x["target_text"].strip(" .,")},
                "code": x["code"], "explanation": explanation_tail(x["explanation"])})
    # overlapping markers of one sentence: keep the first (title first, then body order)
    kept, spans = [], {}
    for (own, (scope, sentence, marker)), f in sorted(findings.items(), key=lambda t: (t[0][0], t[0][1][0] != "TITLE")):
        hay = rows[own]["title"] if scope == "TITLE" else rows[own]["body_text"]
        s0 = hay.find(sentence)
        m0 = s0 + sentence.find(marker)
        span = (m0, m0 + len(marker))
        taken = spans.setdefault((own, scope), [])
        if any(span[0] < e and s < span[1] for s, e in taken):
            dropped += 1
            continue
        taken.append(span)
        kept.append((own, scope, sentence, marker, f))
    propositions, out_findings = {}, []
    for n, (own, scope, sentence, marker, f) in enumerate(kept):
        group = next((g for g in f["groups"] if g in labels), "EVENT")
        propositions.setdefault(group, {"key": group, "normalized_proposition": labels.get(group, m["event"]),
                                        "comparison_overview": labels.get(group, "")})
        out_findings.append({"key": f"finding-{n}", "article": rows[own]["key"], "source_scope": scope,
                             "source_sentence_text": sentence, "marker_text": marker, "categories": sorted(f["codes"]),
                             "explanation": " ".join(f["explanations"]), "display_order": n,
                             "shared_proposition": group,
                             "comparisons": [{**c, "display_rank": r} for r, c in enumerate(f["comparisons"].values())]})
    # feed: the source when it has a comparison, else the article with the most
    per_article = [sum(1 for f in out_findings if f["article"] == r["key"]) for r in rows]
    feed = 0 if per_article[0] else max(range(len(rows)), key=lambda k: per_article[k])
    rows[feed]["is_feed_visible"] = True
    # economy: the code-only lens
    for k, ctx in economic_contexts(folder, fetched, rows, m["event"]).items():
        if category == "ECONOMY":
            rows[k]["economic_context"] = ctx
    # issue table
    tag_key = {f"A{k}": r["key"] for k, r in enumerate(rows)}
    name_key = {meta["publisher"]: rows[k]["key"] for k, meta in enumerate(m["articles"])}
    issues = []
    for r in table_rows:
        outlets, seen = [], set()
        for o in r["outlets"]:
            art = tag_key.get(o.get("article")) or name_key.get(o.get("publisher"))
            if art and art not in seen:
                seen.add(art)
                voice = (o.get("voice") or "").strip()
                outlets.append({"article": art, "position": o["position"],
                                "voice": None if voice in ("", "기자") else voice})
        if outlets:
            issues.append({"key": r["id"], "question": r["question"], "kind": r["kind"], "positions": r["positions"],
                           "outlets": outlets, "wordings": wordings.get(r["id"], [])})
    facts = [{"key": f["id"], "label": f["label"],
              "outlets": list(dict.fromkeys(rows[b["article"]]["key"] for b in f["branches"])),
              "wordings": wordings.get(f["id"], [])} for f in m.get("facts", []) if f.get("branches")]
    # the cluster's other stored articles: kept in the cluster, out of the feed, without analysis
    ours = {norm(r["canonical_url"]) for r in rows}
    leftovers = []
    if old_cluster:
        for a in old_cluster["articles"]:
            if norm(a["canonical_url"]) in ours:
                continue
            leftovers.append({**{k: a[k] for k in ("key", "publisher", "canonical_url", "title", "body_text",
                                                   "published_at")},
                              "category": category, "visibility": a.get("visibility", "VISIBLE"),
                              "is_feed_visible": False})
            if a["publisher"] not in publishers:
                publishers[a["publisher"]] = publisher_row(a["publisher"], index)
    cluster = {"key": key, "internal_label": old_cluster["internal_label"] if old_cluster else m["event"],
               "category": category, "articles": rows + leftovers, "propositions": list(propositions.values()),
               "findings": out_findings, "issue_table": {"event": m["event"], "issues": issues, "facts": facts}}
    print(f"{key} ({'existing' if old_cluster else 'new'}) | {m['event']} | articles {len(rows)} + kept {len(leftovers)}"
          f" | findings {len(out_findings)} (pairs {len(pairs)}, dropped {dropped}) | issues {len(issues)}, facts "
          f"{len(facts)} | feed {m['articles'][feed]['publisher']} ({per_article[feed]})")
    for note in notes:
        print("   note:", note)
    return cluster


_PUBLISHERS_OF = {}


def publisher_row(code: str, index: dict) -> dict:
    """A publisher as some dataset file the database was built from lists it (the align step later takes the
    database's own values)."""
    for hit in {h[3]: h for h in index.values()}.values():
        row = next((p for p in hit_publishers(hit) if p["code"] == code), None)
        if row:
            return row
    # A publisher only the database lists: align (db_news_v6.py) replaces these placeholder values with the stored ones
    return {"code": code, "name_ko": code, "domain": "n.news.naver.com"}


def hit_publishers(hit) -> list:
    name = hit[3]
    if name not in _PUBLISHERS_OF:
        path = next(Path(f) for d in DATASET_DIRS for f in glob.glob(str(Path(d) / "**" / name), recursive=True))
        _PUBLISHERS_OF[name] = json.loads(path.read_text(encoding="utf-8"))["publishers"]
    return _PUBLISHERS_OF[name]


index = stored_index()
publishers = {}
clusters = [build_event(folder, category, key, index, publishers) for folder, category, key in EVENTS]
dataset = {"schema_version": 1, "analysis_version": ANALYSIS_VERSION,
           "publishers": [{**p, "display_order": p.get("display_order", n)} for n, p in enumerate(publishers.values(), 1)],
           "clusters": clusters}
out_path.write_text(json.dumps(dataset, ensure_ascii=False, indent=1), encoding="utf-8")

# Import check into a fresh test database, then every article's analysis as the API projects it.
from django.db import connection  # noqa: E402

connection.creation.create_test_db(verbosity=0)
from server.models import Article  # noqa: E402
from server.news_import import dataset_digest, import_dataset  # noqa: E402
from server.news_queries import article_analysis_payload  # noqa: E402

counts = import_dataset(dataset, dataset_hash=dataset_digest(dataset))
print(f"import check: publishers {counts.publishers}, clusters {counts.clusters}, articles {counts.articles}, "
      f"findings {counts.findings}, comparisons {counts.comparisons}")
for cluster_key in [c["key"] for c in clusters]:
    from server.news_import import _stable_uuid  # noqa: E402
    arts = Article.objects.filter(story_cluster_id=_stable_uuid("cluster", cluster_key)).select_related(
        "publisher", "story_cluster").order_by("-is_feed_visible", "published_at")
    line = []
    for article in arts:
        payload = article_analysis_payload(article)
        frame = payload["frame"]
        front = (frame or {}).get("front") or {}
        shown = front.get("label") or front.get("phrase") and f"«{front['phrase']}»" or " · ".join(
            f"{v['speaker']} «{v['quote']}»" for v in front.get("voices") or [])
        line.append(f"    {article.publisher.name_ko}{'*' if article.is_feed_visible else ''} | A-G "
                    f"{len(payload['findings'])} | {front.get('kind', '-')}: {shown or '-'}")
    print(f"  {cluster_key}:\n" + "\n".join(line))
