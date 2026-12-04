"""Favorable / neutral / critical for each angle, toward what the event is about (evaluation).

angle_view.py put each article at an angle (two calls agreeing); angle_kind.py split reading angles from fact details;
angle_tone.py reworded them. Here one call per batch of events names, for each event, the subject the angles take a
view on (the policy, decision, ruling, project or act at stake; words of the event) and calls each reading angle
favorable, neutral or critical toward it. A fact-detail angle is neutral by code. A second call, blind to the first
labels, gets the same subject and angles and labels them again; an angle keeps its view only when both agree, else it
shows no view.

  angle_stance.py <model> <events root>   -> "subject" on each event and "view" on each angle, summary on stdout
"""
import glob
import hashlib
import json
import sys
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import llm_client as L  # noqa: E402

sys.stdout.reconfigure(encoding="utf-8")
MODEL, ROOT = sys.argv[1], Path(sys.argv[2])
VIEW = ["우호적", "중립", "비판적"]
FACT = "사실 전달 위주"
out_dir = ROOT / "event_issue_db" / "llm" / "angle_stance"


def ask(name, prompt, schema):
    step = f"{name}-" + hashlib.sha256(prompt.encode("utf-8")).hexdigest()[:8]
    cached = out_dir / f"{step}.json"
    if cached.exists():
        return json.loads(cached.read_text(encoding="utf-8"))["output"]
    return L.ask(out_dir, step, prompt, schema, MODEL, "medium")


files = sorted(glob.glob(str(ROOT / "ps_matrix*" / "*" / "angle_view.json")))
data = {p: json.loads(Path(p).read_text(encoding="utf-8")) for p in files}
events = [{"id": f"E{n}", "event": d["event"],
           "angles": [{"id": g["id"], "name": g.get("name_ui") or g["name"], "reading": g.get("reading_ui") or g["reading"]}
                      for g in d["angles"] if g.get("kind") == "의미·시각"]}
          for n, d in enumerate(data.values())]
events = [e for e in events if e["angles"]]
first, second = {}, {}
for i in range(0, len(events), 16):
    part = events[i:i + 16]
    schema = {"type": "object", "additionalProperties": False, "required": ["events"], "properties": {"events": {
        "type": "array", "items": {"type": "object", "additionalProperties": False, "required": ["id", "subject", "views"],
                                   "properties": {"id": {"type": "string", "enum": [e["id"] for e in part]},
                                                  "subject": {"type": "string"},
                                                  "views": {"type": "array", "items": {
                                                      "type": "object", "additionalProperties": False,
                                                      "required": ["angle", "view"], "properties": {
                                                          "angle": {"type": "string"},
                                                          "view": {"type": "string", "enum": VIEW}}}}}}}}}
    prompt = (
        "뉴스 사건마다, 언론사들이 이 사건을 다르게 부각한 초점들입니다.\n"
        "- subject: 초점들이 평가하는 대상 — 사건의 핵심 정책·법안·결정·판결·사업·행위. 사건 문장에 있는 말로 2~6어절 "
        "(예: '민주유공자법', '새만금국제공항 사업', '추경호 의원 무죄 판결', '아파트의 배달 오토바이 출입 제한').\n"
        "- views: 초점마다 그 대상에 우호적(지지·정당화·옹호·추진 차질을 걱정) / 중립(대립·공방·절차를 그대로 전함, "
        "대상 평가와 무관) / 비판적(반대·비판·문제 제기·철회 요구).\n"
        "예: 민주유공자법 — '운동권 특혜·불공정 논란' 비판적, '여야 필리버스터 대치' 중립, '민주화 희생자 예우의 국가 "
        "책무' 우호적. 누가 옳은지는 판단하지 마세요.\n\n" + json.dumps(part, ensure_ascii=False))
    for x in ask("stance", prompt, schema)["events"]:
        first[x["id"]] = x
    check_part = [{"id": e["id"], "subject": first[e["id"]]["subject"], "angles": e["angles"]}
                  for e in part if e["id"] in first]
    schema2 = {"type": "object", "additionalProperties": False, "required": ["events"], "properties": {"events": {
        "type": "array", "items": {"type": "object", "additionalProperties": False, "required": ["id", "views"],
                                   "properties": {"id": {"type": "string", "enum": [e["id"] for e in check_part]},
                                                  "views": {"type": "array", "items": {
                                                      "type": "object", "additionalProperties": False,
                                                      "required": ["angle", "view"], "properties": {
                                                          "angle": {"type": "string"},
                                                          "view": {"type": "string", "enum": VIEW}}}}}}}}}
    prompt2 = (
        "사건마다 대상(subject)과, 기사들이 그 사건을 읽는 시각들이 있습니다. 각 시각을 읽은 독자가 그 기사를 대상에 "
        "대해 긍정적으로 보는 기사라고 느끼면 우호적, 부정적이거나 문제를 제기하는 기사라고 느끼면 비판적, 대상에 대한 "
        "평가 없이 공방·절차·사실을 전한다고 느끼면 중립을 고르세요.\n\n" + json.dumps(check_part, ensure_ascii=False))
    for x in ask("stance_check", prompt2, schema2)["events"]:
        second[x["id"]] = x

agree = total = 0
for n, (p, d) in enumerate(data.items()):
    f, s = first.get(f"E{n}"), second.get(f"E{n}")
    d["subject"] = f["subject"] if f else None
    # a call may name an angle by its id or by the name it was shown; both map to the id
    ids = {k: g["id"] for g in d["angles"] for k in (g["id"], g.get("name_ui"), g["name"]) if k}
    v1 = {ids.get(v["angle"], v["angle"]): v["view"] for v in (f or {}).get("views", [])}
    v2 = {ids.get(v["angle"], v["angle"]): v["view"] for v in (s or {}).get("views", [])}
    for g in d["angles"]:
        if g.get("kind") != "의미·시각":
            g["view"] = "중립"
            continue
        total += 1
        agree += v1.get(g["id"]) is not None and v1.get(g["id"]) == v2.get(g["id"])
        g["view"] = v1.get(g["id"]) if v1.get(g["id"]) == v2.get(g["id"]) else None
    Path(p).write_text(json.dumps(d, ensure_ascii=False, indent=1), encoding="utf-8")
print(f"reading angles {total} | both calls agree {agree} = {agree / max(1, total):.1%}")

feed_views = Counter()
for d in data.values():
    names = {g["id"]: g for g in d["angles"]}
    f = next((a for a in d["articles"] if a["article"] == d["feed"] and a["shown"]), None)
    feed_views[names[f["angle"]]["view"] if f else "카드 없음"] += 1
print(f"feed cards by view {dict(feed_views)}")
for key in ("새만금", "민주유공자법", "추경호", "청담", "서울교통공사", "조작기소 특검법 통과", "신천지 3자"):
    d = next((d for d in data.values() if key in d["event"]), None)
    if not d:
        continue
    names = {g["id"]: g for g in d["angles"]}
    shown = [a for a in d["articles"] if a["shown"]]
    f = next((a for a in shown if a["article"] == d["feed"]), None)
    dist = Counter(names[a["angle"]]["view"] or "판정 보류" for a in shown if a["article"] != d["feed"])
    g = names[f["angle"]] if f else None
    label = (g.get("name_ui") or g["name"]) if g and g.get("kind") == "의미·시각" else FACT
    print(f"\n[{d['event'][:30]}] 대상: {d['subject']}")
    for x in d["angles"]:
        if x.get("kind") == "의미·시각":
            print(f"   {x['view'] or '보류'}: {x.get('name_ui') or x['name']}")
    if f:
        print(f"  피드 {f['outlet']}: {g['view'] or '보류'} · {label} | 다른 언론사: "
              + " · ".join(f"{k} {v}" for k, v in dist.most_common()))
