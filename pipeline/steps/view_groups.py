"""Group the other outlets of each view card by side relative to the feed article (evaluation, code only).

The feed article's angle view (우호적 / 비판적, two calls agreeing, angle_stance.py) sets the sides: other articles
with the same view are on this article's side, the opposite view on the other side, neutral angles and fact angles
in between. When the feed article itself is neutral, the sides are the views themselves (옹호 / 중립 / 비판·우려).
Each article keeps the label angle_owner.py gives it ('같은 초점', '국민의힘의 비판을 앞세움', an angle name, ...).
Writes d["card"]["groups"] = [{side, title, items: [{label, articles: [{article, outlet}]}]}].

  view_groups.py <events root>
"""
import glob
import json
import re
import sys
from collections import Counter
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")
ROOT = Path(sys.argv[1])
REPORTER = "기자 본인"
SHOW = {"더불어민주당": "민주당"}
OBJ = {"비판": "비판을", "우려": "우려를"}
FAVOR = {"비판": "옹호를", "우려": "기대를"}  # a favourable view of a happening reads as hope (angle_owner.favor_word)


def sq(s):
    return re.sub(r"\s+", "", s or "")


def value(angle):
    if angle.get("kind") != "의미·시각":
        return 0
    return {"우호적": 1, "비판적": -1}.get(angle.get("view"), 0)


def label(angle, owner, cover, blame):
    if angle.get("kind") != "의미·시각":
        return "사실 전달"
    if angle.get("view") not in ("비판적", "우호적"):
        name = angle.get("name_ui") or angle["name"]
        return name if all(sq(q) in cover for q in re.findall(r"'([^']+)'", name)) else "다른 초점"
    act = f"{OBJ[blame]} 앞세움" if angle["view"] == "비판적" else f"{FAVOR[blame]} 앞세움"
    return f"{SHOW.get(owner, owner)}의 {act}" if owner else act


def groups_for(d, blame):
    g = {x["id"]: x for x in d["angles"]}
    shown = [a for a in d["articles"] if a["shown"] and a["angle"] in g]
    feed = next(a for a in shown if a["article"] == d["feed"])
    rest = [a for a in shown if a["article"] != d["feed"]]
    f = value(g[feed["angle"]])
    times = Counter(a.get("owner") for a in rest if a.get("owner") not in (None, REPORTER))
    cover = sq(" ".join(a["title"] + a["evidence"] for a in d["articles"]))
    if f:
        sides = [("same", "이 기사와 같은 쪽"), ("neutral", "중립·사실 전달"), ("opposite", "이 기사와 다른 쪽")]
    else:
        sides = [("favor", f"{FAVOR[blame]} 앞세운 기사"), ("neutral", "중립·사실 전달"),
                 ("against", f"{OBJ[blame]} 앞세운 기사")]
    items = {s: {} for s, _ in sides}
    for a in rest:
        y = g[a["angle"]]
        v = value(y)
        if f:
            side = "same" if v == f or a["angle"] == feed["angle"] else "opposite" if v == -f else "neutral"
        else:
            side = "favor" if v == 1 else "against" if v == -1 else "neutral"
        owner = a.get("owner") if times.get(a.get("owner"), 0) >= 2 else None
        text = "같은 초점" if a["angle"] == feed["angle"] else label(y, owner, cover, blame)
        items[side].setdefault(text, []).append({"article": a["article"], "outlet": a["outlet"]})
    return [{"side": s, "title": t, "items": [{"label": k, "articles": v} for k, v in
                                             sorted(items[s].items(), key=lambda kv: (kv[0] != "같은 초점", -len(kv[1])))]}
            for s, t in sides]


def main():
    counts = Counter()
    files = sorted(glob.glob(str(ROOT / "ps_matrix*" / "*" / "angle_view.json")))
    # angle_owner.py's cached subject-kind call: S<n> follows the same sorted file order
    kind_file = max((ROOT / "event_issue_db" / "llm" / "angle_stance").glob("subject_kind-*.json"),
                    key=lambda q: q.stat().st_mtime)
    happening = {int(x["id"][1:]) for x in json.loads(kind_file.read_text(encoding="utf-8"))["output"]["rows"]
                 if x["kind"] == "사건·현상"}
    for n, p in enumerate(files):
        d = json.loads(Path(p).read_text(encoding="utf-8"))
        if not d.get("card"):
            continue
        blame = "우려" if n in happening else "비판"
        d["card"]["groups"] = groups_for(d, blame)
        sided = d["card"]["groups"][0]["side"] == "same"
        counts["feed sided" if sided else "feed neutral"] += 1
        for grp in d["card"]["groups"]:
            counts[f"{'rel' if sided else 'abs'}:{grp['side']} non-empty"] += bool(grp["items"])
        Path(p).write_text(json.dumps(d, ensure_ascii=False, indent=1), encoding="utf-8")
    print(dict(counts))


if __name__ == "__main__":
    main()
