"""View cards for every article of an event, not only the feed article (evaluation, code only, no model call).

angle_view.py, angle_stance.py and angle_owner.py already gave every shown article its angle, the angle's view and
whose words carry it; angle_owner.py and view_groups.py wrote the card of the feed article only. This writes the same
card with each shown article in the feed article's place: its sentence, the other outlets counted by label, and the
other outlets grouped by side relative to it (same rules as angle_owner.py and view_groups.py). Quoted words of an
angle name must be in that article's own text (fetched only for names that quote), as for the feed card. An article
with no agreed angle (or whose angle gives no sentence) gets a card that says nothing about it: "<subject>에 대해 다른
언론사는 이렇게 전했어요." and the other outlets grouped by their own views (favor / neutral / against).

Whether blame reads as criticism or concern is taken from the stored feed card ('우려를' / '기대를' mean a happening);
an event whose feed card shows neither keeps criticism. The feed article's rebuilt card is compared with the stored one.

  view_card_all.py <events root>   -> "cards": {article: card} on each <folder>/angle_view.json, summary on stdout
"""
import glob
import json
import re
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(sys.argv[1])
sys.argv = sys.argv[:1] + [str(ROOT), "none"]  # link_batch setup only
sys.path.insert(0, str(Path(__file__).resolve().parent))
import link_batch as B  # noqa: E402,F401
from server.analysis.v2.article_input import prepare_article  # noqa: E402

sys.stdout.reconfigure(encoding="utf-8")
SHOW = {"더불어민주당": "민주당"}
REPORTER = "기자 본인"
OBJ = {"비판": "비판을", "우려": "우려를"}
FAVOR = {"비판": "옹호를", "우려": "기대를"}


def sq(s):
    return re.sub(r"\s+", "", s or "")


def quotes_in(name, hay):
    return all(sq(q) in hay for q in re.findall(r"'([^']+)'", name))


def value(angle):
    if angle.get("kind") != "의미·시각":
        return 0
    return {"우호적": 1, "비판적": -1}.get(angle.get("view"), 0)


def label(angle, owner, cover, blame):
    """view_groups.label / angle_owner.other_label."""
    if angle.get("kind") != "의미·시각":
        return "사실 전달"
    if angle.get("view") not in ("비판적", "우호적"):
        name = angle.get("name_ui") or angle["name"]
        return name if quotes_in(name, cover) else "다른 초점"
    act = f"{OBJ[blame]} 앞세움" if angle["view"] == "비판적" else f"{FAVOR[blame]} 앞세움"
    return f"{SHOW.get(owner, owner)}의 {act}" if owner else act


def blame_of(d):
    text = json.dumps(d.get("card") or {}, ensure_ascii=False)
    return "우려" if "우려를" in text or "기대를" in text else "비판"


def card_for(d, me, g, shown, blame, own_text):
    """angle_owner.run's card and view_groups.groups_for with article `me` in the feed article's place."""
    x = g[me["angle"]]
    name = (x.get("name_ui") or x["name"]) if x.get("kind") == "의미·시각" else None
    if name and re.search(r"'[^']+'", name):
        hay = sq(own_text() + " ".join(a["title"] + a["evidence"] for a in d["articles"]))
        if not quotes_in(name, hay):
            name = None
    rest = [a for a in shown if a["article"] != me["article"]]
    times = Counter(a.get("owner") for a in rest if a.get("owner") not in (None, REPORTER))
    cover = sq(" ".join(a["title"] + a["evidence"] for a in d["articles"]))
    others = Counter()
    for a in rest:
        if a["angle"] == me["angle"]:
            others["같은 초점"] += 1
            continue
        owner = a.get("owner") if times.get(a.get("owner"), 0) >= 2 else None
        others[label(g[a["angle"]], owner, cover, blame)] += 1
    if x.get("kind") != "의미·시각":
        head = "사실 전달 위주로 전해요"
    elif x.get("view") in ("비판적", "우호적") and me.get("owner") not in (None, REPORTER):
        head = "speaker"
    else:
        head = None
    if head is None and name is None:
        return None
    subj = d.get("subject") or "이 사건"
    act = {"비판적": OBJ[blame], "우호적": FAVOR[blame]}.get(x.get("view"))
    if act and name and act[:2] in name and me.get("owner") in (None, REPORTER):
        act = None
    who = me.get("owner") if me.get("owner") not in (None, REPORTER) else None
    if x.get("kind") != "의미·시각":
        sentence = f"{subj}에 대해 사실 전달 위주로 전해요."
    elif name and act and who:
        sentence = f"{subj}에 대해 {name}에 초점을 두어 {SHOW.get(who, who)}의 {act} 앞세웠어요."
    elif name and act and me.get("owner") == REPORTER:
        sentence = f"{subj}에 대해 {name}에 초점을 두어 {act} 앞세웠어요."
    elif name:
        sentence = f"{subj}에 대해 {name}에 초점을 뒀어요."
    elif act and who:
        sentence = f"{subj}에 대해 {SHOW.get(who, who)}의 {act} 앞세웠어요."
    else:
        sentence = None
    f = value(x)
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
            side = "same" if v == f or a["angle"] == me["angle"] else "opposite" if v == -f else "neutral"
        else:
            side = "favor" if v == 1 else "against" if v == -1 else "neutral"
        owner = a.get("owner") if times.get(a.get("owner"), 0) >= 2 else None
        text = "같은 초점" if a["angle"] == me["angle"] else label(y, owner, cover, blame)
        items[side].setdefault(text, []).append({"article": a["article"], "outlet": a["outlet"]})
    groups = [{"side": s, "title": t, "items": [{"label": k, "articles": v} for k, v in
                                               sorted(items[s].items(), key=lambda kv: (kv[0] != "같은 초점", -len(kv[1])))]}
              for s, t in sides]
    return {"subject": subj, "sentence": sentence, "focus": name,
            "others": [{"label": k, "count": v} for k, v in others.most_common()], "groups": groups}


def card_without_angle(d, me_id, g, shown, blame):
    """An article with no agreed angle: no sentence about it, only the other outlets grouped by their own views."""
    rest = [a for a in shown if a["article"] != me_id]
    if not rest:
        return None
    subj = d.get("subject") or "이 사건"
    times = Counter(a.get("owner") for a in rest if a.get("owner") not in (None, REPORTER))
    cover = sq(" ".join(a["title"] + a["evidence"] for a in d["articles"]))
    sides = [("favor", f"{FAVOR[blame]} 앞세운 기사"), ("neutral", "중립·사실 전달"),
             ("against", f"{OBJ[blame]} 앞세운 기사")]
    items = {s: {} for s, _ in sides}
    others = Counter()
    for a in rest:
        y = g[a["angle"]]
        v = value(y)
        owner = a.get("owner") if times.get(a.get("owner"), 0) >= 2 else None
        text = label(y, owner, cover, blame)
        others[text] += 1
        items["favor" if v == 1 else "against" if v == -1 else "neutral"].setdefault(text, []).append(
            {"article": a["article"], "outlet": a["outlet"]})
    groups = [{"side": s, "title": t, "items": [{"label": k, "articles": v} for k, v in
                                               sorted(items[s].items(), key=lambda kv: -len(kv[1]))]}
              for s, t in sides]
    return {"subject": subj, "sentence": f"{subj}에 대해 다른 언론사는 이렇게 전했어요.", "focus": None,
            "others": [{"label": k, "count": v} for k, v in others.most_common()], "groups": groups,
            "without_angle": True}


def run(p):
    d = json.loads(Path(p).read_text(encoding="utf-8"))
    g = {x["id"]: x for x in d["angles"]}
    shown = [a for a in d["articles"] if a["shown"] and a["angle"] in g]
    m = json.loads((Path(p).parent / "matrix.json").read_text(encoding="utf-8"))
    blame = blame_of(d)
    cards, stats = {}, Counter()

    for me in shown:
        url = m["articles"][int(me["article"][1:])]["url"]

        def own_text(url=url):
            full = prepare_article(url)
            return full["title"] + full["body"]

        c = card_for(d, me, g, shown, blame, own_text)
        if c and c["sentence"]:
            cards[me["article"]] = c
    for a in d["articles"]:
        if a["article"] not in cards:
            c = card_without_angle(d, a["article"], g, shown, blame)
            if c:
                cards[a["article"]] = c
                stats["cards without own angle"] += 1
            else:
                stats["no card"] += 1
    stats["cards"] = len(cards)
    stats["articles"] = len(d["articles"])
    old = d.get("card")
    new = cards.get(d.get("feed"))
    if old and old.get("sentence"):
        same = new is not None and all(new[k] == old.get(k) for k in ("sentence", "others", "groups"))
        stats["feed card same" if same else "feed card DIFFERENT"] += 1
        if not same:
            print(f"  feed differs in {d['folder'] if 'folder' in d else p}: "
                  f"{(old or {}).get('sentence')} || {(new or {}).get('sentence')}")
    d["cards"] = cards
    Path(p).write_text(json.dumps(d, ensure_ascii=False, indent=1), encoding="utf-8")
    return d, stats


if __name__ == "__main__":
    total = Counter()
    for p in sorted(glob.glob(str(ROOT / "ps_matrix*" / "*" / "angle_view.json"))):
        _, s = run(p)
        total.update(s)
        total["events"] += 1
    print(dict(total))
