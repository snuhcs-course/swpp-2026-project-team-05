"""Reword the angles so the app never speaks the article's evaluation in its own voice (evaluation).

Every reading angle of angle_view.json gets a name and a one-line description where an evaluative word of the
article's stays inside single quotes (the article's word, not the app's), and the description ends in
"~라는 시각을 앞세워요." or "~에 초점을 둬요.". Code checks both: an evaluative word outside quotes or another ending
keeps the original wording out of the card (name only, with the evaluative word quoted by code).

  angle_tone.py <model> <events root>   -> "name_ui" and "reading_ui" on every reading angle, examples on stdout
"""
import glob
import hashlib
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
sys.path.insert(0, str(Path(__file__).resolve().parent.parent.parent))  # the repository root
import llm_client as L  # noqa: E402
from server.analysis.staged import lexicon as X  # noqa: E402

sys.stdout.reconfigure(encoding="utf-8")
MODEL, ROOT = sys.argv[1], Path(sys.argv[2])
EVAL_WORDS = set(X.EVALUATIVE) | {"갑질", "특혜", "무리한", "부실", "졸속", "무마", "용두사미", "보복", "면죄부", "불공정",
                                  "꼼수", "참사", "망신", "폭거", "횡포", "무능", "무책임", "황당", "막무가내", "야합",
                                  "탄압", "독재", "폭주", "내로남불", "선심", "포퓰리즘", "억지", "궤멸", "숙청", "표류"}
ENDINGS = ("시각을 앞세워요.", "초점을 둬요.")


def outside_quotes(text: str) -> list:
    bare = re.sub(r"'[^']*'|‘[^’]*’|\"[^\"]*\"|“[^”]*”", " ", text)
    return [w for w in EVAL_WORDS if w in bare]


def quote_code(name: str) -> str:
    for w in sorted(EVAL_WORDS, key=len, reverse=True):
        if w in re.sub(r"'[^']*'", " ", name):
            name = name.replace(w, f"'{w}'", 1)
    return name


files = sorted(glob.glob(str(ROOT / "ps_matrix*" / "*" / "angle_view.json")))
data = {p: json.loads(Path(p).read_text(encoding="utf-8")) for p in files}
items = [{"id": f"{n}:{g['id']}", "event": d["event"], "name": g["name"], "reading": g["reading"]}
         for n, (p, d) in enumerate(data.items()) for g in d["angles"] if g.get("kind") == "의미·시각"]
out_dir = ROOT / "event_issue_db" / "llm" / "angle_tone"
got = {}
for i in range(0, len(items), 70):
    part = items[i:i + 70]
    schema = {"type": "object", "additionalProperties": False, "required": ["rows"], "properties": {"rows": {
        "type": "array", "items": {"type": "object", "additionalProperties": False, "required": ["id", "name", "reading"],
                                   "properties": {"id": {"type": "string", "enum": [x["id"] for x in part]},
                                                  "name": {"type": "string"}, "reading": {"type": "string"}}}}}}
    prompt = (
        "뉴스 앱이 기사마다 '이 기사의 초점'을 보여 줍니다. 앱은 어느 쪽이 옳은지 말하지 않고, 기사가 사건을 어떻게 "
        "읽는지만 전합니다. 초점마다 name과 reading을 다시 쓰세요.\n"
        "- 평가·감정이 담긴 말(갑질, 특혜, 무리한, 부실, 무마, 보복, 졸속 등)은 기사 쪽 표현이므로 반드시 작은따옴표로 "
        "감싸세요. 예: \"입주민 '갑질' 비판\", \"특검의 '무리한 기소' 비판\".\n"
        "- name: 2~6어절 명사구.\n"
        "- reading: 한 문장, 해요체, 반드시 '~라는 시각을 앞세워요.' 또는 '~에 초점을 둬요.'로 끝냄. 예: \"출입 제한을 "
        "'갑질'로 보는 라이더들의 현수막 문구를 앞세워, 배달 기사를 무시한다는 시각을 앞세워요.\"\n"
        "- 뜻은 바꾸지 마세요.\n\n" + json.dumps(part, ensure_ascii=False))
    step = "angle_tone-" + hashlib.sha256(prompt.encode("utf-8")).hexdigest()[:8]
    cached = out_dir / f"{step}.json"
    out = (json.loads(cached.read_text(encoding="utf-8"))["output"] if cached.exists()
           else L.ask(out_dir, step, prompt, schema, MODEL, "medium"))
    got.update({x["id"]: x for x in out["rows"]})

ok = bad = 0
for n, (p, d) in enumerate(data.items()):
    for g in d["angles"]:
        if g.get("kind") != "의미·시각":
            continue
        x = got.get(f"{n}:{g['id']}") or {}
        name, reading = (x.get("name") or "").strip(), (x.get("reading") or "").strip()
        if name and reading and not outside_quotes(name) and not outside_quotes(reading) and reading.endswith(ENDINGS):
            g["name_ui"], g["reading_ui"] = name, reading
            ok += 1
        else:
            g["name_ui"], g["reading_ui"] = quote_code(g["name"]), ""
            bad += 1
    Path(p).write_text(json.dumps(d, ensure_ascii=False, indent=1), encoding="utf-8")
print(f"reading angles {ok + bad} | passed the checks {ok} | name only {bad}")
for key in ("새만금", "민주유공자법", "추경호", "청담", "신천지 3자", "포괄임금"):
    d = next((d for d in data.values() if key in d["event"]), None)
    if d:
        for g in d["angles"]:
            if g.get("kind") == "의미·시각":
                print(f"  [{d['event'][:18]}] {g['name_ui']} — {g['reading_ui'] or '(설명 없음)'}")
