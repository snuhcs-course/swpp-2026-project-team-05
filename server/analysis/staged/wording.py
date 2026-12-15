"""Two closed checks on the wordings an event's comparisons quote, run by pipeline/steps/expand_compare2.py.

  same fact  model, effort low  per sibling pair: two outlets whose wordings were each kept as a comparison for the same
                                highlight of a third article. same (the two state the same fact, however differently
                                worded) / other (another fact, actor, cause or time) (prompts/same_fact.md). A same pair
                                is linked both ways.
  tone       model, effort low  per wording: how the reporter's words present the development, POS (기대·긍정) /
                                FACT (사실 전달) / NEG (우려·비판) (prompts/tone.md)

Code writes the summary of a sibling link: "같은 사실을 <A>는 '<a>'로(<tone>), <B>는 '<b>'로(<tone>) 전합니다."
`ask` is `ask(step, prompt, schema, effort) -> dict`. No database access here.
"""

from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import Callable

PROMPTS = Path(__file__).resolve().parent / "prompts"
SAME_FACT_BRIEF = (PROMPTS / "same_fact.md").read_text(encoding="utf-8")
TONE_BRIEF = (PROMPTS / "tone.md").read_text(encoding="utf-8")
PAIRS_PER_CALL, WORDINGS_PER_CALL = 30, 30
TONES = ("POS", "FACT", "NEG")
TONE_KO = {"POS": "기대·긍정", "FACT": "사실 전달", "NEG": "우려·비판"}

Ask = Callable[[str, str, dict, str], dict]


def _obj(**props) -> dict:
    return {"type": "object", "properties": props, "required": list(props), "additionalProperties": False}


def _enum(*values) -> dict:
    return {"type": "string", "enum": list(values)}


SAME_FACT_SCHEMA = _obj(items={"type": "array", "items": _obj(n={"type": "integer"}, same=_enum("same", "other"))})
TONE_SCHEMA = _obj(items={"type": "array", "items": _obj(n={"type": "integer"}, tone=_enum(*TONES))})


def _bracket(sentence: str, phrase: str) -> str:
    at = sentence.find(phrase)
    return sentence if at < 0 or not phrase else f"{sentence[:at]}[[{phrase}]]{sentence[at + len(phrase):]}"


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
    return name + ("은" if _last_hangul(name) else "는")


def by_means(phrase: str) -> str:
    """'<phrase>'로 / '<phrase>'으로: 으로 after a final consonant other than ㄹ."""
    jong = _last_hangul(phrase)
    return f"'{phrase}'" + ("으로" if jong and jong != 8 else "로")


def sibling_summary(a: dict, b: dict) -> str:
    """a / b = {publisher, phrase, tone ("" when unknown)}; both phrases are quoted exactly."""
    def side(s: dict) -> str:
        tone = TONE_KO.get(s.get("tone") or "")
        return f"{topic(s['publisher'])} {by_means(s['phrase'])}" + (f"({tone})" if tone else "")
    return f"같은 사실을 {side(a)}, {side(b)} 전합니다."


def _batched(items: list, size: int, fn, workers: int) -> list:
    batches = [items[k:k + size] for k in range(0, len(items), size)]
    with ThreadPoolExecutor(max(1, workers)) as pool:
        return list(pool.map(fn, batches))


def same_fact(pairs: list[dict], ask: Ask, workers: int = 2) -> dict[str, bool]:
    """Pair id -> True when the two wordings state the same fact. A pair the model skipped is not linked.

    Each pair: {id, hub: {publisher, phrase}, a / b: {publisher, sentence, phrase}}."""
    def one(batch: list[dict]) -> dict:
        blocks = []
        for n, p in enumerate(batch, 1):
            blocks.append("\n".join([
                f"### {n}", f"기준 기사: {p['hub']['publisher']} «{p['hub']['phrase']}»",
                f"기사 1 ({p['a']['publisher']}): {_bracket(p['a']['sentence'], p['a']['phrase'])}",
                f"기사 2 ({p['b']['publisher']}): {_bracket(p['b']['sentence'], p['b']['phrase'])}"]))
        answer = ask("same_fact", f"{SAME_FACT_BRIEF}\n\n# 짝\n" + "\n\n".join(blocks), SAME_FACT_SCHEMA, "low")
        got = {x["n"]: x.get("same") for x in answer.get("items", [])}
        return {p["id"]: got.get(n) == "same" for n, p in enumerate(batch, 1)}

    out = {}
    for part in _batched(pairs, PAIRS_PER_CALL, one, workers):
        out.update(part)
    return out


def label_tones(items: list[dict], ask: Ask, workers: int = 2) -> dict[str, str]:
    """Wording id -> POS | FACT | NEG. A wording the model skipped gets no tone.

    Each item: {id, publisher, sentence, phrase, others: [{publisher, phrase}]}."""
    def one(batch: list[dict]) -> dict:
        blocks = []
        for n, item in enumerate(batch, 1):
            lines = [f"### {n}", f"{item['publisher']}: {_bracket(item['sentence'], item['phrase'])}"]
            lines += [f"다른 언론 {o['publisher']}: «{o['phrase']}»" for o in item.get("others", [])]
            blocks.append("\n".join(lines))
        answer = ask("tone", f"{TONE_BRIEF}\n\n# 표현\n" + "\n\n".join(blocks), TONE_SCHEMA, "low")
        got = {x["n"]: x.get("tone") for x in answer.get("items", [])}
        return {item["id"]: got.get(n) for n, item in enumerate(batch, 1)}

    out = {}
    for part in _batched(items, WORDINGS_PER_CALL, one, workers):
        out.update({k: v for k, v in part.items() if v in TONES})
    return out
