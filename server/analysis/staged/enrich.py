"""Stages run on stored analysis after import: more comparisons per highlight and the tone of each highlight.

  S7  model, effort low  per sibling pair (two outlets compared to the same highlight of a third article, not to each
                         other): show or withhold, the A-G code, the stronger side (prompts/sibling.md); code writes the
                         summary "<label>: <outlet 1>는 '<phrase 1>', <outlet 2>는 '<phrase 2>'로 전해, ..."
  S8  model, effort low  per highlight: how the reporter's wording presents the development, POS (기대·긍정) /
                         FACT (사실 전달) / NEG (우려·비판) (prompts/tone.md)

Inputs are plain dicts that server/comparison_enrichment.py builds from the database; `ask` is the staged analysis's
`ask(step, prompt, schema, effort) -> dict`. No database access here.
"""

from __future__ import annotations

import hashlib
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import Callable

PROMPTS = Path(__file__).resolve().parent / "prompts"
SIBLING_BRIEF = (PROMPTS / "sibling.md").read_text(encoding="utf-8")
TONE_BRIEF = (PROMPTS / "tone.md").read_text(encoding="utf-8")
PAIRS_PER_S7_CALL, ITEMS_PER_S8_CALL, CALLS_AT_ONCE = 8, 15, 8
TONES = ("POS", "FACT", "NEG")

Ask = Callable[[str, str, dict, str], dict]

LABELS = {"A": "보도 태도가 드러나는 표현", "B": "발언을 규정하는 표현", "C": "행위를 규정하는 표현",
          "D": "정도를 강조하는 표현", "E": "평가·감정이 담긴 표현", "F": "한쪽의 명명이 반영된 표현",
          "G": "확신·범주화가 드러나는 표현"}
STRONGER = {"A": "말한 사람의 태도를 더 드러내", "B": "발언에 평가를 더 실어", "C": "행위를 더 세게 규정해",
            "D": "정도를 더 강조해", "E": "평가나 감정을 더 담아", "F": "이름에 판단을 더 담아", "G": "더 단정적으로"}


def _obj(**props) -> dict:
    return {"type": "object", "properties": props, "required": list(props), "additionalProperties": False}


def _enum(*values) -> dict:
    return {"type": "string", "enum": list(values)}


SIBLING_SCHEMA = _obj(items={"type": "array", "items": _obj(
    n={"type": "integer"}, verdict=_enum("show", "withhold"), code=_enum("none", *LABELS),
    stronger=_enum("1", "2", "sim"))})
TONE_SCHEMA = _obj(items={"type": "array", "items": _obj(n={"type": "integer"}, tone=_enum(*TONES))})


def _in_parallel(fn, jobs: list) -> list:
    with ThreadPoolExecutor(CALLS_AT_ONCE) as pool:
        return list(pool.map(fn, jobs))


def _bracket(sentence: str, start: int, end: int) -> str:
    return f"{sentence[:start]}[[{sentence[start:end]}]]{sentence[end:]}"


def _last_hangul(text: str) -> int | None:
    """Final-consonant index (0 = none) of the last Hangul syllable, ignoring trailing quotes and punctuation."""
    for ch in reversed(text):
        if "가" <= ch <= "힣":
            return (ord(ch) - 0xAC00) % 28
        if ch.isalnum():
            return None
    return None


def topic(name: str) -> str:
    """은 / 는 after a publisher name."""
    jong = _last_hangul(name)
    return name + ("은" if jong else "는")


def by_means(phrase: str) -> str:
    """'<phrase>'로 / '<phrase>'으로: 으로 after a final consonant other than ㄹ."""
    jong = _last_hangul(phrase)
    return f"'{phrase}'" + ("으로" if jong and jong != 8 else "로")


# ---------- S7 ----------

def _flipped(pair: dict) -> bool:
    key = f"{pair['a']['marker_text']}|{pair['b']['marker_text']}"
    return int(hashlib.sha256(key.encode("utf-8")).hexdigest(), 16) % 2 == 1


def sibling_summary(pair: dict, code: str, stronger: str) -> str:
    """Stronger is 'a', 'b' or ''. The summary quotes both phrases exactly, in the a / b order."""
    a, b = pair["a"], pair["b"]
    head = f"{LABELS[code]}: {topic(a['publisher'])} {by_means(a['marker_text'])}, {topic(b['publisher'])} {by_means(b['marker_text'])}"
    if stronger in ("a", "b"):
        return f"{head} 전해, {pair[stronger]['publisher']} 쪽이 {STRONGER[code]} 들립니다."
    return f"{head} 전합니다."


def judge_siblings(pairs: list[dict], ask: Ask) -> dict[str, dict]:
    """Pair id -> {verdict, code, stronger ('a' | 'b' | ''), summary}. A pair the model skipped is withheld.

    Each pair: {id, a, b, hub} with a / b = {publisher, sentence_text, sentence: [s, e], marker: [s, e], marker_text}
    (offsets in the same title or body) and hub = {publisher, marker_text}. The two sides are shown in an order fixed
    by a hash of the phrases, so the model's first-slot habit does not always favour one side."""
    batches = [pairs[k:k + PAIRS_PER_S7_CALL] for k in range(0, len(pairs), PAIRS_PER_S7_CALL)]

    def block(n: int, pair: dict) -> str:
        sides = [pair["b"], pair["a"]] if _flipped(pair) else [pair["a"], pair["b"]]
        lines = [f"### {n}", f"기준 기사: {pair['hub']['publisher']} «{pair['hub']['marker_text']}»"]
        for k, s in enumerate(sides, 1):
            start = s["marker"][0] - s["sentence"][0]
            lines.append(f"기사 {k} ({s['publisher']}): "
                         f"{_bracket(s['sentence_text'], start, start + len(s['marker_text']))}")
        return "\n".join(lines)

    def one(batch: list[dict]) -> dict:
        text = "\n\n".join(block(n, p) for n, p in enumerate(batch, 1))
        answer = ask("s7", f"{SIBLING_BRIEF}\n\n# 짝\n{text}", SIBLING_SCHEMA, "low")
        got = {x["n"]: x for x in answer.get("items", [])}
        return {p["id"]: got.get(n) for n, p in enumerate(batch, 1)}

    by_id = {p["id"]: p for p in pairs}
    out = {}
    for part in _in_parallel(one, batches):
        for pid, x in part.items():
            pair = by_id[pid]
            if not x or x["verdict"] != "show" or x["code"] not in LABELS:
                out[pid] = {"verdict": "withhold", "code": None, "stronger": "", "summary": ""}
                continue
            first, second = ("b", "a") if _flipped(pair) else ("a", "b")
            stronger = {"1": first, "2": second}.get(x["stronger"], "")
            out[pid] = {"verdict": "show", "code": x["code"], "stronger": stronger,
                        "summary": sibling_summary(pair, x["code"], stronger)}
    return out


# ---------- S8 ----------

def label_tones(items: list[dict], ask: Ask) -> dict[str, str]:
    """Finding id -> POS | FACT | NEG. A highlight the model skipped gets no tone.

    Each item: {id, publisher, sentence, marker: [s, e] within the sentence, others: [{publisher, phrase}]}."""
    batches = [items[k:k + ITEMS_PER_S8_CALL] for k in range(0, len(items), ITEMS_PER_S8_CALL)]

    def block(n: int, item: dict) -> str:
        lines = [f"### {n}", f"{item['publisher']}: {_bracket(item['sentence'], *item['marker'])}"]
        lines += [f"다른 언론 {o['publisher']}: «{o['phrase']}»" for o in item.get("others", [])]
        return "\n".join(lines)

    def one(batch: list[dict]) -> dict:
        text = "\n\n".join(block(n, item) for n, item in enumerate(batch, 1))
        answer = ask("s8", f"{TONE_BRIEF}\n\n# 표현\n{text}", TONE_SCHEMA, "low")
        got = {x["n"]: x.get("tone") for x in answer.get("items", [])}
        return {item["id"]: got.get(n) for n, item in enumerate(batch, 1)}

    out = {}
    for part in _in_parallel(one, batches):
        out.update({fid: tone for fid, tone in part.items() if tone in TONES})
    return out
