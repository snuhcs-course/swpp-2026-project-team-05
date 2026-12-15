"""Which angles read the event and which only carry a fact of it (evaluation).

angle_view.py's angles are sometimes a detail of the story (a schedule, a procedure step, the content of a ruling)
rather than a reading of what the event means. One closed call per batch of angles labels each: a reading (a problem,
value, consequence, responsibility or conflict the event is made about) or a fact detail. Articles at a fact-detail
angle are shown as "사실 전달 위주" and those angles merge into one.

  angle_kind.py <model> <events root>   -> "kind" on every angle of <folder>/angle_view.json, examples on stdout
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
KIND = ["의미·시각", "사실 세부"]
FACT = "사실 전달 위주"

files = sorted(glob.glob(str(ROOT / "ps_matrix*" / "*" / "angle_view.json")))
data = {p: json.loads(Path(p).read_text(encoding="utf-8")) for p in files}
items = [{"id": f"{n}:{g['id']}", "event": d["event"], "name": g["name"], "reading": g["reading"]}
         for n, (p, d) in enumerate(data.items()) for g in d["angles"]]
out_dir = ROOT / "event_issue_db" / "llm" / "angle_kind"
got = {}
for i in range(0, len(items), 80):
    part = items[i:i + 80]
    schema = {"type": "object", "additionalProperties": False, "required": ["labels"], "properties": {"labels": {
        "type": "array", "items": {"type": "object", "additionalProperties": False, "required": ["id", "kind"],
                                   "properties": {"id": {"type": "string", "enum": [x["id"] for x in part]},
                                                  "kind": {"type": "string", "enum": KIND}}}}}}
    prompt = (
        "뉴스 사건마다 언론사들이 부각한 초점들입니다. 초점마다 고르세요.\n"
        "- 의미·시각: 사건을 어떤 문제·가치·결과·책임·갈등으로 읽는가 (예: '집값 상승 우려', '소비 활성화 기대', "
        "'특검의 무리한 기소 비판', '운동권 특혜·불공정 논란', '조류충돌·환경 검토 부실').\n"
        "- 사실 세부: 해석 없이 사건의 한 사실을 전함 — 일정·절차·수치·판결 내용·누가 무엇을 했는지 (예: '파업 돌입 "
        "일정', '공포안 국무회의 상정 시점', '1심 유지된 유죄·형량', '양대 노조의 높은 찬성률').\n\n"
        + json.dumps(part, ensure_ascii=False))
    step = "angle_kind-" + hashlib.sha256(prompt.encode("utf-8")).hexdigest()[:8]
    cached = out_dir / f"{step}.json"
    out = (json.loads(cached.read_text(encoding="utf-8"))["output"] if cached.exists()
           else L.ask(out_dir, step, prompt, schema, MODEL, "medium"))
    got.update({x["id"]: x["kind"] for x in out["labels"]})

for n, (p, d) in enumerate(data.items()):
    for g in d["angles"]:
        g["kind"] = got.get(f"{n}:{g['id']}", "의미·시각")
    Path(p).write_text(json.dumps(d, ensure_ascii=False, indent=1), encoding="utf-8")


def card(d):
    names = {g["id"]: (g["name"] if g["kind"] == "의미·시각" else FACT) for g in d["angles"]}
    readings = {g["id"]: g["reading"] for g in d["angles"]}
    shown = [a for a in d["articles"] if a["shown"]]
    feed = next((a for a in shown if a["article"] == d["feed"]), None)
    dist = Counter(names[a["angle"]] for a in shown if a["article"] != d["feed"])
    return feed, names, readings, dist


print(f"angles {len(items)} | {dict(Counter(got.values()))}")
events_all_fact = sum(all(g["kind"] == "사실 세부" for g in d["angles"]) for d in data.values())
print(f"events whose angles are all fact details {events_all_fact}/{len(data)}")
feeds = [card(d) for d in data.values()]
print(f"feed cards: reading {sum(1 for f, n, r, s in feeds if f and n[f['angle']] != FACT)} | fact {sum(1 for f, n, r, s in feeds if f and n[f['angle']] == FACT)}"
      f" | none {sum(1 for f, *_ in feeds if not f)}")
want = ["새만금", "추경호", "민주유공자법", "서울교통공사", "조작기소 특검법 통과", "대우조선", "청담", "장동혁", "포괄임금"]
for key in want:
    d = next((d for d in data.values() if key in d["event"]), None)
    if not d:
        continue
    f, names, readings, dist = card(d)
    if not f:
        continue
    print(f"\n[{d['event']}]\n  {f['outlet']} «{f['title'][:40]}»\n  이 기사의 초점: {names[f['angle']]}"
          + (f" — {readings[f['angle']]}" if names[f['angle']] != FACT else "")
          + f"\n  다른 언론사: {' · '.join(f'{k} {v}' for k, v in dist.most_common())}")
