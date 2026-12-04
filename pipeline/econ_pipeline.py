"""Code-first economic analysis v0 for one cluster of same-event economic articles.

Design (reports/FrameLESS 경제 기사 분석 문헌.md): code decides; a rule without a clear cue abstains, and only those
items become closed questions for the model (not sent in v0: the queue is written out so its size can be measured).

  P0 prep      code   title / lead (first three body sentences) / body rows, Kiwi tokens; subtitle lines before the
                      byline are marked
  P1 event     code   event_core: the title (or subtitle) clause that most titles share ('은행 대출 연체율 0.59%',
                      'IMF, 韓 성장률 3.3%→3.9% 전망'); its words are the act terms ('기준금리', '인하') and its
                      organisation words the actor terms ('한은'); actors also from the words in at least half of the
                      titles + leads; the act also as a verb phrase ('금리를 내리')
  P2 channel   code   channel terms longest first; a change / tone word takes the nearest channel term before it and
                      the terms coordinated with it ('집값과 가계부채를 자극'); several channels and no change word ->
                      the channel abstains
  P3 signals   code   link: strong (act term, the act's verb phrase, '이번', a sentence-initial anaphor), anchored
                      (same day or ongoing, on a channel of the headline, in an article linked to the event), weak
                      (an earlier sentence of the paragraph is strong), actor (only the actor), none;
                      time (past / same day / future, 'N일' against the event date); modality of the reported clause
                      (inside '…다고 말했다': Kiwi EP, ETM+것/수, '-ㄹ까', G mode 2, forecast verbs); causal connective
                      (certain / ambiguous / source marker) and its direction (event before it = effect, after it =
                      the event's reason); change or effect word; number
  P4 role      code   decide_role: R0 other, R1 background, R1b reason of the event, R2 certain cause, R3 forecast,
                      R4 same-day reaction, R5 headline; otherwise abstain with a closed question (Q1-Q3)
  P5 tone      code   explicit evaluative words only (change words such as 회복·반등 are a direction, not a tone),
                      negation after the word ('우려는 크지 않다' -> 제한적), an eased concern ('우려 완화' -> 기대),
                      contrast (the clause after 다만/지만 is the main one), the sentence-final word wins; 우려 and
                      기대 together abstain
  P6 voice     code   quotative ending + reporting verb or quote marks -> quote; hearsay forms -> unattributed; else
                      reporter. Source category = earliest title / organisation word; a quote with no source takes the
                      previous source of the paragraph (floating quote)
  P7 numbers   code   value + unit, nearest unit-compatible indicator before it, basis words, form, level or change
  P8 profile   code   focus (channels with an effect in title / lead), tone per channel (position-weighted majority of
                      우려 / 기대 / 제한적, else 관측), sources, numbers
  P9 compare   code   focus, tone per channel, sources, numbers per indicator (event indicators left out)

  python econ_pipeline.py --golden <golden json> --articles <dir> --out <dir>
"""
import argparse
import json
import math
import re
import sys
from collections import Counter, defaultdict
from functools import lru_cache
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE), str(HERE / "article")]
sys.stdout.reconfigure(encoding="utf-8")

import econ_lexicon as X  # noqa: E402

WEIGHT = {"title": 3, "lead": 2, "body": 1}
POS_KO = {"title": "제목", "lead": "첫 문단", "body": "본문"}
ROLE_KO = {"effect_realized": "영향·실현", "effect_forecast": "영향·전망", "background": "배경", "other": "기타",
           "abstain": "기권"}
OPPOSED = ("우려", "기대", "제한적")
EVENT_STOP = {"기자", "이날", "오전", "오후", "현재", "포인트", "종합", "속보", "단독", "분석", "연합뉴스", "뉴시스", "서울", "뉴스"}
QUOTE = re.compile(X.QUOTE_RE)
_kiwi = None


def kiwi():
    global _kiwi
    if _kiwi is None:
        from kiwipiepy import Kiwi
        _kiwi = Kiwi()
    return _kiwi


@lru_cache(maxsize=None)
def tokens(text: str) -> tuple:
    return tuple((t.form, t.tag, t.start, t.start + t.len) for t in kiwi().tokenize(text))


# ---------- P0 ----------
def clean_title(title: str) -> str:
    return re.split(r"\s+[|:]\s+(?=[^|:]*(뉴스|신문|일보|경제)\s*$)", title or "")[0].strip()


def prep(article: dict) -> list[dict]:
    title = clean_title(article.get("title"))
    rows = [{"sid": "T0", "pos": "title", "para": -1, "text": title, "index": None, "start": 0, "end": len(title),
             "sub_end": None}]
    for n, s in enumerate(article.get("sentences") or []):
        rows.append({"sid": f"S{n}", "pos": "lead" if n < 3 else "body", "para": s.get("paragraph_index", n),
                     "text": s["text"], "index": s.get("sentence_index", n), "start": s.get("start"),
                     "end": s.get("end"), "sub_end": None})
    mark_subtitles(rows)
    return rows


BYLINE = re.compile(r"[\[(][^\])\n]{0,25}=[^\])\n]{0,30}[\])]|[가-힣]{2,4}\s?기자\s?=")
FINAL = re.compile(r"(?:다|요|까)[.!?]?[\"”’']?\s*$")


def mark_subtitles(rows: list) -> None:
    """Subtitle lines between the title and the byline or first sentence ('분기 말 부실채권 정리에 전월보다 0.10%p
    하락'): short, no sentence ending. A subtitle glued before the byline ('…고정 지출 경계[세종=이데일리 …]') ends
    there."""
    for r in rows[1:8]:
        text = r["text"]
        m = BYLINE.search(text)
        if m and m.start() > 0 and not FINAL.search(text[:m.start()]):
            r["sub_end"] = m.start()
            return
        if m or FINAL.search(text) or len(text) > 80:
            return
        r["sub_end"] = len(text)


# ---------- P1 ----------
CLAUSE_CUT = re.compile(r"…|⋯|\.{3}|\s\|\s|\s-\s")
TAG_TAIL = re.compile(r"\s*[\[(][^\])\d][^\])]{0,13}[\])]\s*$")  # '(종합)', '[분석+]', '[시황]'
NOUNISH = ("NNG", "NNP", "NNB", "SN", "SL", "SH", "XSN", "XPN")
ALIAS = {"韓": "한국", "한국은행": "한은"}
TOKEN_STOP = {"올해", "내년", "작년", "지난해", "이날", "오전", "오후", "현재", "장", "초반", "기자", "종합", "속보", "단독",
              "분석", "시황", "뉴스", "기준", "기록", "동월", "전월", "전년", "발표", "집계", "현황", "잠정", "수준", "가장",
              "대비", "이후", "최근", "한달", "한달새"}
TIME_TOKEN = re.compile(r"\d+(?:월|일|년|시|분|개월)(?:말|초|중|께)?")
ACT_STOP = {"한국"}


def clause_spans(text: str, end: int | None = None) -> list[tuple[int, int]]:
    """Clauses of a title or subtitle ('…', '...', ' | '), without a trailing tag, edge punctuation or an outer quote."""
    end = len(text) if end is None else end
    out, start = [], 0
    for m in list(CLAUSE_CUT.finditer(text[:end])) + [None]:
        a, b = start, (m.start() if m else end)
        tag = TAG_TAIL.search(text[a:b])
        if tag:
            b = a + tag.start()
        while a < b and text[a] in " ,":
            a += 1
        while b > a and text[b - 1] in " ,.:":
            b -= 1
        if b - a >= 2 and text[a] in "\"“‘'" and text[b - 1] in "\"”’'":
            a, b = a + 1, b - 1
        for open_q, close_q in (("“", "”"), ("‘", "’")):  # a quote cut by '…': keep the quoted words only
            seg = text[a:b]
            if open_q in seg and close_q not in seg[seg.rfind(open_q):]:
                a += seg.rfind(open_q) + 1
            seg = text[a:b]
            if close_q in seg and open_q not in seg[:seg.find(close_q)]:
                b = a + seg.find(close_q)
        if b - a >= 2:
            out.append((a, b))
        start = m.end() if m else end
    return out


def normalize(s: str) -> str:
    n = s.lower().replace("%포인트", "%p").replace(",", "")
    n = re.sub(r"(\d+\.\d*?)0+(?=%|$)", r"\1", n)  # 2.50% -> 2.5%
    n = re.sub(r"\.(?=%|$)", "", n)
    n = re.sub("發$", "", n)
    return ALIAS.get(n, n)


def content_tokens(text: str) -> dict:
    """{normalized: surface} for the noun groups written as one word ('기준금리', '연체율', '0.25%p', '5100선'), minus
    time words, stop words and single syllables."""
    groups, cur = [], []
    for f, tag, s, e in tokens(text):
        if (tag in NOUNISH or (tag == "SW" and f == "%")) and cur and cur[-1][3] == s:
            cur.append((f, tag, s, e))
            continue
        if cur:
            groups.append(cur)
        cur = [(f, tag, s, e)] if tag in NOUNISH else []
    if cur:
        groups.append(cur)
    out = {}
    for g in groups:
        if all(t == "NNB" for _, t, _, _ in g):
            continue
        surface = text[g[0][2]:g[-1][3]]
        n = normalize(surface)
        if n in TOKEN_STOP or TIME_TOKEN.fullmatch(n) or re.fullmatch(r"[가-힣]", n):
            continue
        out.setdefault(n, surface)
    return out


def front_units(rows: list) -> list[dict]:
    """The title's clauses and the subtitles' clauses, with their offsets in their sentence."""
    out = []
    for r in rows:
        if r["sid"] == "T0" or r["sub_end"]:
            for a, b in clause_spans(r["text"], r["sub_end"]):
                out.append({"sid": r["sid"], "level": "title" if r["sid"] == "T0" else "sub", "a": a, "b": b,
                            "text": r["text"][a:b]})
    return out


def event_core(rows_by: dict) -> dict:
    """The event as most titles state it. Shared words are those in the titles and subtitles of at least three
    quarters of the articles. Each article's event clause is its title clause (else subtitle clause) with at least two
    shared words, scored by shared words minus other words (numbers aside: '2.50%' and '2.5%' are one fact); the event
    line is the best of them, shortest first. Its words are the act terms, its organisation words the actor terms."""
    units = {k: front_units(rows) for k, rows in rows_by.items()}
    toks = {k: [content_tokens(u["text"]) for u in us] for k, us in units.items()}
    df = Counter()
    for k in units:
        df.update(set().union(*toks[k]) if toks[k] else set())
    shared = {t for t, c in df.items() if c >= max(2, math.ceil(0.75 * len(units)))}

    def score(ts: dict) -> tuple[int, int]:
        sh = sum(t in shared for t in ts)
        return sh - sum(t not in shared and not t[0].isdigit() for t in ts), sh

    core = {}
    for k, us in units.items():
        for level in ("title", "sub"):
            cands = [i for i, u in enumerate(us) if u["level"] == level and score(toks[k][i])[1] >= 2]
            if cands:
                core[k] = max(cands, key=lambda i: (score(toks[k][i]), -i))
                break
    order = list(units)
    line, words = "", {}
    if core:
        k, i = max(core.items(), key=lambda kv: (score(toks[kv[0]][kv[1]]), -len(units[kv[0]][kv[1]]["text"]),
                                                 -order.index(kv[0])))
        line, words = units[k][i]["text"], toks[k][i]
    actor_words = [w.lower() for w in X.ACTOR_HINTS + X.SOURCES["해외당국"] + X.SOURCES["한국은행"] + ("금감원", "거래소")]
    actor = [s for n, s in words.items() if any(h in n for h in actor_words)]
    act = [s for n, s in words.items() if not n[0].isdigit() and s not in actor and n not in ACT_STOP
           and s not in X.FRAMING]
    return {"line": line, "act": act, "actor": actor, "shared": sorted(shared), "core": core, "units": units,
            "tokens": toks}


def event_terms(clusters: dict) -> tuple[list, list]:
    channel_terms = [t for ts in X.CHANNEL_TERMS.values() for t in ts]
    df = Counter()
    for rows in clusters.values():
        seen = set()
        for r in rows[:4]:  # title + lead
            text = re.sub(r"\([^)]*\)|\[[^\]]*\]", lambda m: " " * len(m.group(0)), r["text"])  # bylines
            nouns = [(f, s, e) for f, tag, s, e in tokens(r["text"])
                     if tag in ("NNG", "NNP") and text[s:e].strip() and f not in EVENT_STOP]
            seen.update(n for n, _, _ in nouns if len(n) >= 2)
            seen.update(a + b for (a, _, ea), (b, sb, _) in zip(nouns, nouns[1:]) if ea == sb)  # written as one word
        df.update(seen)
    picked = {t for t, c in df.items() if c >= math.ceil(len(clusters) / 2)}
    picked = {t for t in picked if not any(t in ct and t != ct for ct in channel_terms) and t not in channel_terms}
    picked = {t for t in picked if not any(t != o and t in o for o in picked)}  # keep the pair, drop its parts
    actor = sorted(t for t in picked if any(h in t for h in X.ACTOR_HINTS))
    return sorted(picked - set(actor)), actor


OF_CHANNEL = re.compile(r"^\s*의?\s*$")


def event_positions(text: str, act: list) -> list[int]:
    """Where the event is named. An act term that is the act of a channel term ('대출금리 인하', '대출 금리의 인하',
    '대출금리를 내리') names a change in that channel, not the event."""
    spans = channel_spans(text)
    flat = text.replace(" ", "")
    out = []
    for t in act:
        for m in re.finditer(re.escape(t), text):
            if not any(e <= m.start() and OF_CHANNEL.match(text[e:m.start()]) for _, e, _, _ in spans):
                out.append(m.start())
        if t not in text and t in flat:  # '금리 인하' written apart
            out.append(text.find(t[0]))
        for verb_key, pattern in X.EVENT_VERB_PATTERNS.items():
            if verb_key in t:
                out += [m.start() for m in re.finditer(pattern, text)
                        if not any(s <= m.start() < e for s, e, _, _ in spans)]
    return sorted(set(out))


# ---------- P2 ----------
def channel_spans(text: str) -> list[tuple]:
    masked = text
    for m in X.CHANNEL_MASK:
        masked = masked.replace(m, "□" * len(m))
    terms = sorted(((t, ch) for ch, ts in X.CHANNEL_TERMS.items() for t in ts), key=lambda x: -len(x[0]))
    taken, spans = [False] * len(masked), []
    for term, ch in terms:
        for m in re.finditer(re.escape(term), masked):
            if not any(taken[m.start():m.end()]):
                for i in range(m.start(), m.end()):
                    taken[i] = True
                if term in X.CHANNEL_CONTEXT and not any(w in text for w in X.CHANNEL_CONTEXT[term]):
                    continue  # '수입의 원천' is income, not imports
                spans.append((m.start(), m.end(), ch, term))
    return sorted(spans)


COORD = re.compile(r"^\s*(과|와|및|·|,|이나|나|이며)?\s*$")


def assign_channels(text: str) -> tuple[list, str, list]:
    spans = channel_spans(text)
    if not spans:
        return [], "none", spans
    attached = []
    triggers = X.CHANGE + X.EFFECT_WORDS + tuple(w for ws in X.TONE.values() for w in ws)
    for w in triggers:
        for m in re.finditer(re.escape(w), text):
            before = [s for s in spans if s[1] <= m.start()]
            if not before:
                continue
            group = [before[-1]]
            for prev in reversed(before[:-1]):  # coordinated with the nearest one
                if COORD.match(text[prev[1]:group[-1][0]].replace(prev[3], "")):
                    group.append(prev)
                else:
                    break
            for s in group:
                if s[2] not in attached:
                    attached.append(s[2])
    if attached:
        return attached, "attached", spans
    found = list(dict.fromkeys(s[2] for s in spans))
    return found, "single" if len(found) == 1 else "ambiguous", spans


# ---------- P3 ----------
def time_signal(text: str, event_day: int) -> set:
    found = set()
    if any(w in text for w in X.TIME_PAST):
        found.add("past")
    if any(w in text for w in X.TIME_SAME):
        found.add("same")
    if any(w in text for w in X.TIME_FUTURE):
        found.add("future")
    for m in re.finditer(r"(지난\s*)?(\d{1,2})일", text):
        day = int(m.group(2))
        found.add("past" if m.group(1) or day < event_day else "same" if day == event_day else "future")
    return found


def reported_clause(text: str) -> str:
    """The clause a reporting verb reports ('…어렵다고 입을 모았다' -> '…어렵다'): its modality is the content's."""
    m = QUOTE.search(text)
    return text[:m.start() + 2] if m else text


def modality(text: str) -> str:
    clause = reported_clause(text)
    toks = tokens(clause)
    future = any(t == "EP" and f == "겠" for f, t, _, _ in toks) or any(
        t == "ETM" and f in ("ᆯ", "을", "ㄹ") and i + 1 < len(toks) and toks[i + 1][0] in ("것", "수")
        for i, (f, t, _, _) in enumerate(toks)) or any(f in ("ᆯ까", "을까") for f, _, _, _ in toks)
    if future or any(w in clause for w in X.G_MODES[2]) or any(w in text for w in X.FORECAST_VERBS):
        return "unrealized"
    if any(w in clause for w in X.ONGOING):
        return "ongoing"
    if any(t == "EP" and f in ("었", "았", "였") for f, t, _, _ in toks):
        return "realized"
    return "none"


def causal(text: str, event_pos: list) -> tuple[str, str]:
    """(kind, direction): direction 'event_first' when the event is mentioned before the connective (the clause after
    it is the effect), 'event_after' when only after it (the clause before it is the event's reason)."""
    for kind, words in (("certain", X.CAUSAL_CERTAIN), ("ambiguous", X.CAUSAL_AMBIGUOUS)):
        hits = [m.start() for w in words for m in re.finditer(re.escape(w), text)]
        if hits:
            c = min(hits)
            if not event_pos:
                return kind, "unknown"
            return kind, "event_first" if min(event_pos) < c else "event_after"
    if any(w in text for w in X.SOURCE_MARKERS):
        return "source", "unknown"
    return "none", "unknown"


def link_of(row: dict, act: list, actor: list, strong_paras: set, lead_linked: bool) -> tuple[str, list]:
    text = row["text"]
    pos = event_positions(text, act)
    if pos or any(d in text for d in X.DEMONSTRATIVES) or text.lstrip().startswith(X.INITIAL_ANAPHORS):
        return "strong", pos
    if row["para"] in strong_paras or (row["pos"] == "lead" and lead_linked):
        return "weak", pos
    if any(a in text for a in actor):
        return "actor", pos
    return "none", pos


# ---------- P4 ----------
def decide_role(sig: dict, row: dict, tone: str) -> tuple[str, str, str | None]:
    """(role, rule, question template when abstaining)."""
    realized = "effect_forecast" if sig["modality"] == "unrealized" else "effect_realized"
    link, kind, direction = sig["link"], sig["causal"], sig["direction"]
    if not sig["change"] and tone in ("관측", "없음") and not sig["number"]:
        return "other", "R0 변화·평가·수치 없음", None
    if kind == "certain" and direction == "event_after":
        return "background", "R1b 사건의 이유(연결어 뒤에 사건)", None
    if "past" in sig["time"] and "same" not in sig["time"] and link != "strong" and sig["modality"] != "unrealized":
        return "background", "R1 사건 이전 시간 + 사건 연결 없음", None
    if link == "strong" and kind == "certain":
        return realized, "R2 사건 + 확정 인과(동사 포함)", None
    if link in ("strong", "weak") and (sig["modality"] == "unrealized" or sig["forecast_verb"]):
        return "effect_forecast", f"R3 사건 연결({link}) + 전망 양태", None
    if link in ("strong", "anchored") and ("same" in sig["time"] or sig["modality"] == "ongoing") and sig["change"] \
            and direction != "event_after":
        return "effect_realized", f"R4 사건 연결({link}) + 당일·진행 변화", None
    if row["pos"] == "title" and sig["article_linked"] and (sig["change"] or tone in OPPOSED):
        return realized, "R5 제목: 사건 기사 + 변화·평가", None
    if link in ("none", "actor"):
        return "abstain", f"Q1 사건 연결 단서 없음({link})", ROLE_QUESTION
    if kind == "ambiguous":
        return "abstain", "Q2 모호한 연결어만 있음", ROLE_QUESTION
    return "abstain", "Q3 시간·양태·인과 단서 부족", ROLE_QUESTION


ROLE_QUESTION = "이 문장의 {ch} 서술은 이번 사건({ev})의 영향인가요, 사건 전 상황·배경인가요, 이번 사건과 무관한가요? (영향/배경/무관/불명)"
TONE_QUESTION = "이 문장이 {ch}에 대해 쓴 평가어는 우려·기대·제한적 중 무엇인가요? 평가어가 없으면 관측 (우려/기대/제한적/관측/불명)"
FALLBACK_BRIEF = """# 닫힌 질문
경제 기사 문장마다 질문 하나에 보기 중 하나로만 답한다. 기사가 옳은지는 판단하지 않는다.
- 영향: 이번 사건 때문에 그 경로에 생긴 일이나 생길 일(시장 반응, 기대, 우려, 영향이 작다는 평가 포함)
- 배경: 사건 전부터 있던 상황, 사건이 일어난 이유
- 무관: 이번 사건과 관계없는 다른 소식
- 톤은 문장에 쓰인 평가어로만 고른다(경제적으로 좋은지 나쁜지가 아니다). 오르다·내리다 같은 방향어만 있으면 관측
- 문장만으로 정할 수 없으면 불명"""
FALLBACK_SCHEMA = {"type": "object", "additionalProperties": False, "required": ["answers"],
                   "properties": {"answers": {"type": "array", "items": {
                       "type": "object", "additionalProperties": False, "required": ["id", "answer"],
                       "properties": {"id": {"type": "string"}, "answer": {"type": "string", "enum": [
                           "영향", "배경", "무관", "우려", "기대", "제한적", "관측", "불명"]}}}}}}


def ask_fallback(items: list, event_label: str, model: str, log_dir: Path) -> dict:
    """One call for an article: every abstained role and tone as a closed question. Answers are applied by code."""
    import llm_client as L
    questions = []
    for n, i in enumerate(items):
        ch = X.CHANNEL_NAMES.get(i["channel"], "")
        if i["role"] == "abstain":
            questions.append((f"R{n}", n, "role", ROLE_QUESTION.format(ch=ch, ev=event_label), i["text"]))
        if i["tone"] == "기권" and i["role"] != "other":
            questions.append((f"T{n}", n, "tone", TONE_QUESTION.format(ch=ch), i["text"]))
    if not questions:
        return {}
    body = "\n".join(f"- {qid}: 문장 «{text}»\n  질문: {q}" for qid, _, _, q, text in questions)
    answer = L.ask(log_dir, "fallback", f"{FALLBACK_BRIEF}\n\n# 사건\n{event_label}\n\n# 질문\n{body}",
                   FALLBACK_SCHEMA, model, "low")
    got = {a["id"]: a["answer"] for a in answer.get("answers", [])}
    allowed = {"role": ("영향", "배경", "무관", "불명"), "tone": ("우려", "기대", "제한적", "관측", "불명")}
    for qid, n, kind, q, _ in questions:
        a = got.get(qid, "불명")
        item = items[n]
        item.setdefault("asked", []).append({"kind": kind, "question": q, "answer": a})
        if a not in allowed[kind] or a == "불명":
            continue
        if kind == "role":
            item["role"] = {"영향": "effect_forecast" if item["signals"]["modality"] == "unrealized" else
                            "effect_realized", "배경": "background", "무관": "other"}[a]
            item["rule"] = f"LLM: {a}"
        else:
            item["tone"], item["tone_rule"] = a, f"LLM: {a}"
    return got


# ---------- P5 ----------
def _clause_end(text: str, start: int) -> int:
    m = re.compile(r"[,.!?…]|지만|다만|면서|며 |고 ").search(text, start)
    return m.start() if m else len(text)


def tone_of(text: str) -> tuple[str, str]:
    """(tone, rule). Tones: 우려 / 기대 / 제한적 / 관측 / 기권."""
    main, side = text, ""
    cuts = [m.end() for c in X.CONTRAST for m in re.finditer(re.escape(c), text)]
    if cuts and max(cuts) < len(text) - 2:
        main, side = text[max(cuts):], text[:max(cuts)]
    if any(d in main for d in X.DOUBLE_NEGATION):
        return "기권", "T9 이중 부정"
    if any(r in main for r in X.REACH_NEGATION):
        return "우려", "T3 기대 도달 부정"
    hits = []
    for tone, words in X.TONE.items():
        for w in words:
            for m in re.finditer(re.escape(w), main):
                window = main[m.end():_clause_end(main, m.end())]
                if w == "기대" and (re.search(X.EXPECTATION, main[:m.start()]) or main[m.end():].startswith("인플레")):
                    continue  # an expectation ('주택가격 상승 기대'), not optimism
                if tone == "우려" and any(e in window for e in X.EASED):
                    hits.append((m.start(), "기대", w))  # '우려를 일부 완화' is the opposite view
                    continue
                negated = any(n in window for n in X.NEGATION) and not any(w2 in w for w2 in ("않", "없", "어렵")) \
                    and not any(r in window for r in X.RHETORICAL)
                if negated and tone == "제한적":
                    return "기권", "T9 제한 표현의 부정"
                hits.append((m.start(), "제한적" if negated else tone, w))
    if not hits:
        return "관측", "T0 평가어 없음"
    if {"우려", "기대"} <= {k for _, k, _ in hits}:
        return "기권", "T9 우려·기대 단서 충돌"
    _, kind, word = max(hits)
    return kind, f"T1 문말 평가어 «{word}»" + (" (대조 뒤 절)" if side else "")


# ---------- P6 ----------
NAMED = re.compile(r"(?<![한이그두각])[가-힣]{1,3}\s(?:[가-힣A-Za-z]+\s)?[가-힣A-Za-z]*(?:총재|교수|연구위원|이코노미스트|"
                   r"애널리스트|랩장|센터장|장관|운용역|연구원|위원장|대표)")
TOPIC = re.compile(r"\S+[은는]\s")
LOCUS = re.compile(X.HEARSAY_LOCUS)


def source_in(phrase: str) -> str | None:
    hits = [(phrase.find(w), cat) for cat, ws in X.SOURCES.items() for w in ws if w in phrase]
    return min(hits)[1] if hits else None


def voice_of(text: str) -> tuple[str, str | None, bool]:
    """(voice, source, named). The source is looked for only where the speaker stands: before the first quote mark
    ('이 연구위원은 "…'), else in the topic phrase of an indirect quote ('부동산 시장 전문가들은 …고 입을 모았다'), else after
    the last quote mark; an unattributed report takes its locus ('부동산 시장에서는'). Words in the reported content
    ('새 정부의 초기', '은행권의 대출금리가') are not speakers. A quote with no speaker is filled in by the caller."""
    quoted = [text.find(q) for q in X.QUOTE_MARKS if q in text]
    if quoted or QUOTE.search(text):
        if quoted:
            before, after = text[:min(quoted)], text[max(text.rfind(q) for q in X.QUOTE_MARKS) + 1:]
        else:
            m = TOPIC.search(text)
            before, after = (text[:m.end()] if m else ""), ""
        source = source_in(before) or source_in(after)
        return "인용", source, bool(NAMED.search(before))
    if any(h in text for h in X.HEARSAY):
        m = LOCUS.search(text)
        return "무주체 전언", (source_in(m.group(0)) if m else None) or "익명·일반화", False
    return "기자 서술", None, False


# ---------- P7 ----------
_N = r"\d[\d,]*(?:\.\d+)?(?:[천백]\d*)?"
# A Korean compound amount is one number ('747조2423억원', '746조4천917억원', '1억 2000만원'); its last word is the unit.
NUM = re.compile(rf"{_N}\s?(?:조|억|만)(?:\s?{_N}\s?(?:억|만))*(?:\s?(?:원|달러|명|건|가구))?"
                 rf"|{_N}\s*(?:%p|%P|%포인트|%|bp|원|달러|배|포인트|명|건|가구)")


def numbers_of(text: str) -> list[dict]:
    out = []
    for m in NUM.finditer(text):
        unit = re.search(r"(%p|%P|%포인트|%|bp|원|달러|조|억|만|배|포인트|명|건|가구)$", m.group(0)).group(1)
        form = "pp" if unit in ("%p", "%P", "%포인트", "bp") else "pct" if unit == "%" else \
            "points" if unit == "포인트" else "amount" if unit in ("원", "달러", "조", "억", "만") else "count"
        before = [(text.rfind(i, 0, m.start()), i) for i in X.INDICATORS
                  if text.rfind(i, 0, m.start()) >= 0 and form in X.INDICATOR_UNITS.get(i, "")]
        after = text[m.end():m.end() + 14]
        indicator = max(before)[1] if before else None
        out.append({"value": m.group(0), "indicator": X.INDICATOR_CANON.get(indicator, indicator),
                    "basis": [b for b in X.BASIS if b in text], "form": form,
                    "kind": "change" if any(w in after for w in X.CHANGE + ("대비",)) else "level"})
    return out


# ---------- one article ----------
def analyze_article(rows: list, act: list, actor: list, event_day: int, event_label: str) -> list[dict]:
    strong_paras, items, last_source = set(), [], {}
    links = {}
    lead_linked = any(event_positions(r["text"], act) for r in rows[:4])  # the lead (with title) names the event
    for row in rows:
        link, pos = link_of(row, act, actor, strong_paras, lead_linked)
        links[row["sid"]] = (link, pos)
        if link == "strong" and row["para"] >= 0:
            strong_paras.add(row["para"])
    article_linked = any(links[r["sid"]][0] == "strong" for r in rows[:4])
    title_channels = set(assign_channels(rows[0]["text"])[0])
    for row in rows:
        text = row["text"]
        chans, how, _ = assign_channels(text)
        tone, tone_rule = tone_of(text)
        voice, source, named = voice_of(text)
        if voice == "인용":
            if source is None:
                source = last_source.get(row["para"])  # floating quote ('그러면서 "…', '그는 "…')
            if source:
                last_source[row["para"]] = source
        link, pos = links[row["sid"]]
        kind, direction = causal(text, pos)
        base = {"time": time_signal(text, event_day), "modality": modality(text), "causal": kind,
                "direction": direction, "change": any(w in text for w in X.CHANGE + X.EFFECT_WORDS),
                "number": bool(re.search(r"\d", text)), "forecast_verb": any(w in text for w in X.FORECAST_VERBS),
                "article_linked": article_linked}
        nums = numbers_of(text)
        for ch in chans or [None]:
            if ch is None and not nums:
                continue
            item_link = link
            if link in ("none", "actor", "weak") and article_linked and ch in title_channels and \
                    ("same" in base["time"] or base["modality"] == "ongoing"):
                item_link = "anchored"
            sig = {**base, "link": item_link}
            role, rule, question = decide_role(sig, row, tone) if ch else ("other", "경로 없음(숫자만)", None)
            items.append({"sid": row["sid"], "pos": row["pos"], "index": row["index"], "start": row["start"],
                          "end": row["end"], "text": text, "channel": ch, "channel_how": how,
                          "role": role, "rule": rule,
                          "question": question.format(ch=X.CHANNEL_NAMES[ch], ev=event_label) if question else None,
                          "tone": tone, "tone_rule": tone_rule, "voice": voice, "source": source, "named": named,
                          "signals": {**sig, "time": sorted(sig["time"])}, "numbers": nums})
    return items


# ---------- P8 / P9 ----------
def profile(items: list) -> dict:
    effects = [i for i in items if i["role"].startswith("effect") and i["channel"]]
    score, front, tones = Counter(), Counter(), defaultdict(Counter)
    for i in effects:
        score[i["channel"]] += WEIGHT[i["pos"]]
        if i["pos"] in ("title", "lead"):
            front[i["channel"]] += WEIGHT[i["pos"]]
        if i["tone"] in OPPOSED:
            tones[i["channel"]][i["tone"]] += WEIGHT[i["pos"]]
    ranked = sorted(front, key=lambda c: (-front[c], -score[c])) or sorted(score, key=lambda c: -score[c])[:1]
    tone = {c: (tones[c].most_common(1)[0][0] if tones[c] else "관측") for c in score}
    sources, nums, seen = Counter(), defaultdict(list), set()
    for i in items:
        if i["sid"] in seen:
            continue
        seen.add(i["sid"])
        if i["source"]:
            sources[i["source"]] += 1
        for n in i["numbers"]:
            if n["indicator"] and n["value"] not in [o["value"] for o in nums[n["indicator"]]]:
                nums[n["indicator"]].append({**n, "sid": i["sid"], "index": i["index"]})
    return {"focus": ranked[:2], "score": dict(score), "tone": tone, "sources": dict(sources), "numbers": dict(nums)}


def _order(item: dict) -> int:
    return -1 if item["sid"] == "T0" else int(item["sid"][1:])


def representative(items: list, ch: str, tone: str | None) -> dict | None:
    """The sentence that shows an article's tone on a channel: an effect sentence in that tone that names the event
    ('이번 기준금리 인하가 집값엔 …') before one that only stands near it, then front first."""
    cands = [i for i in items if i["channel"] == ch and i["role"].startswith("effect") and i["tone"] == tone]
    return min(cands, key=lambda i: (i["signals"]["link"] != "strong", -WEIGHT[i["pos"]], _order(i))) if cands else None


def at(item: dict | None) -> dict:
    """Where a sentence is: body offsets as the A-G highlights use them, or the title."""
    if not item:
        return {"sentence_index": None, "where": None, "start": None, "end": None, "text": None}
    return {"sentence_index": item["index"], "where": "title" if item["pos"] == "title" else "body",
            "start": item["start"], "end": item["end"], "text": item["text"]}


def compare(profiles: dict, items: dict, event_words: list) -> list[dict]:
    """economic_comparison: only what differs between the articles (focus, tone per channel), plus the sources and
    the numbers each article chose; each side points to its sentence."""
    out = []
    focus = {k: p["focus"] for k, p in profiles.items() if p["focus"]}
    if len({f[0] for f in focus.values()}) > 1:
        out.append({"type": "focus", "sides": [{"article": k, "channels": f} for k, f in focus.items()]})
    for ch in sorted({c for p in profiles.values() for c in p["tone"]}):
        by = {k: p["tone"][ch] for k, p in profiles.items() if ch in p["tone"]}
        if len(by) > 1 and len(set(by.values())) > 1:
            out.append({"type": "tone", "channel": ch, "sides": [
                {"article": k, "tone": t, **at(representative(items[k], ch, t))} for k, t in by.items()]})
    out.append({"type": "sources", "sides": [{"article": k, "counts": p["sources"]} for k, p in profiles.items()]})
    for ind in sorted({i for p in profiles.values() for i in p["numbers"]}):
        if any(w in ind for w in event_words):
            continue
        out.append({"type": "numbers", "indicator": ind, "sides": [
            {"article": k, "values": [{f: n[f] for f in ("value", "basis", "kind")} | {"sentence_index": n["index"]}
                                      for n in p["numbers"][ind]]}
            for k, p in profiles.items() if ind in p["numbers"]]})
    return out


def comparison_lines(comparison: list, names: dict) -> list[str]:
    lines = []
    for c in comparison:
        if c["type"] == "focus":
            lines.append("초점: " + " / ".join(f"{names[s['article']]} " + "·".join(X.CHANNEL_NAMES[ch] for ch in s["channels"])
                                             for s in c["sides"]))
        elif c["type"] == "tone":
            lines.append(f"톤 · {X.CHANNEL_NAMES[c['channel']]}: " + " ↔ ".join(
                f"{names[s['article']]} '{s['tone']}'" + (f" «{s['text'][:45]}»" if s["text"] else "") for s in c["sides"]))
        elif c["type"] == "sources":
            lines.append("정보원: " + " / ".join(f"{names[s['article']]} {s['counts'] or '없음'}" for s in c["sides"]))
        else:
            lines.append(f"숫자 · {c['indicator']}: " + " / ".join(
                f"{names[s['article']]} " + ", ".join(f"{v['value']}({'·'.join(v['basis']) or '-'})" for v in s["values"][:4])
                for s in c["sides"]))
    return lines


HIGHLIGHT_MAX = 5


def pick_evidence(items: list, pr: dict, contrast: list) -> list[dict]:
    """Sentences highlighted in the body: per focus channel its front sentence and the sentence showing the article's
    tone on it, plus the sentence each tone contrast points to. At most HIGHLIGHT_MAX, kept in that priority, shown in
    text order. 관측 sentences count: a channel with no evaluative word still needs its evidence."""
    chosen = {}
    effects = [i for i in items if i["channel"] and i["role"].startswith("effect")]

    def add(i, reason, rank):
        e = chosen.setdefault(i["sid"], {"item": i, "channels": [], "reasons": [], "rank": rank})
        # the sentence's other effect channels, when the article's tone on them is this sentence's tone
        for o in [i] + [o for o in effects if o["sid"] == i["sid"] and pr["tone"].get(o["channel"]) == i["tone"]]:
            e["channels"] += [] if o["channel"] in e["channels"] else [o["channel"]]
        e["reasons"] += [] if reason in e["reasons"] else [reason]
        e["rank"] = min(e["rank"], rank)

    for ch in pr["focus"]:
        cands = [i for i in effects if i["channel"] == ch]
        if cands:
            add(min(cands, key=lambda i: (-WEIGHT[i["pos"]], _order(i))), "focus", 0)
    for ch in contrast:
        rep = representative(items, ch, pr["tone"].get(ch))
        if rep:
            add(rep, "tone_contrast", 1)
    for ch in pr["focus"]:
        rep = representative(items, ch, pr["tone"].get(ch))
        if rep:
            add(rep, "focus_tone", 2)
    kept = sorted(chosen.values(), key=lambda e: (e["rank"], _order(e["item"])))[:HIGHLIGHT_MAX]
    return sorted(kept, key=lambda e: _order(e["item"]))


def decided_by(item: dict, model: str | None) -> dict:
    one = lambda rule: f"llm:{model}" if rule.startswith("LLM") else "code:" + rule.split()[0]  # noqa: E731
    return {"role": one(item["rule"]), "tone": one(item["tone_rule"])}


def economic_context(items: list, pr: dict, contrast: list, event_words: list, model: str | None) -> dict:
    chans = [i for i in items if i["channel"]]
    return {
        "focus": pr["focus"],
        "tone": {c: pr["tone"][c] for c in sorted(pr["tone"], key=lambda c: (c not in pr["focus"], -pr["score"][c]))},
        "evidence": [{**at(e["item"]), "channels": e["channels"], "role": e["item"]["role"], "tone": e["item"]["tone"],
                      "voice": e["item"]["voice"], "source": e["item"]["source"], "named": e["item"]["named"],
                      "reasons": e["reasons"], "decided_by": decided_by(e["item"], model)}
                     for e in pick_evidence(items, pr, contrast)],
        "sources": pr["sources"],
        "numbers": [{"indicator": ind, "value": n["value"], "basis": n["basis"], "kind": n["kind"],
                     "sentence_index": n["index"]}
                    for ind, ns in pr["numbers"].items() if not any(w in ind for w in event_words) for n in ns],
        "decided": {"candidates": len(chans), "role_by_llm": sum(i["rule"].startswith("LLM") for i in chans),
                    "role_open": sum(i["role"] == "abstain" for i in chans)},
    }


def article_report(name, rows, items, pr, act, actor, code_roles, model, seconds) -> str:
    by_sid = defaultdict(list)
    for i in items:
        by_sid[i["sid"]].append(i)
    asked = [(i, a) for i in items for a in i.get("asked", [])]
    opus_roles = sum(1 for i in items if i["rule"].startswith("LLM"))
    total = sum(code_roles.values())
    who = "Opus" if model and "opus" in model else (model or "LLM")
    md = [f"# {name} · 경제 분석 결과\n",
          f"- 사건어(코드 추출): 행위 {act}, 주체 {actor}",
          f"- (문장, 경로) 후보 {total}개: 코드 판정 {total - code_roles['abstain']}개, "
          f"{model or 'LLM'}에 질문 {len(asked)}개(역할 {sum(a['kind'] == 'role' for _, a in asked)} · "
          f"톤 {sum(a['kind'] == 'tone' for _, a in asked)}), 그 답으로 역할이 정해진 후보 {opus_roles}개"
          + (f", 호출 1번 {seconds}초" if seconds is not None else ""),
          "\n## 1. 기사 요약\n", "| 항목 | 결과 |", "|---|---|",
          f"| 초점 | {', '.join(X.CHANNEL_NAMES[c] for c in pr['focus']) or '없음'} |",
          "| 경로별 톤 | " + ", ".join(f"{X.CHANNEL_NAMES[c]} {t}" for c, t in pr["tone"].items()) + " |",
          "| 영향 문장 점수 | " + ", ".join(f"{X.CHANNEL_NAMES[c]} {s}" for c, s in
                                        sorted(pr["score"].items(), key=lambda x: -x[1])) + " |",
          "| 정보원 | " + ", ".join(f"{c} {n}" for c, n in sorted(pr["sources"].items(), key=lambda x: -x[1])) + " |",
          "| 숫자 | " + "; ".join(f"{ind}: " + ", ".join(n["value"] + (f"({'·'.join(n['basis'])})" if n["basis"] else "")
                                                       for n in ns) for ind, ns in pr["numbers"].items()) + " |",
          "\n## 2. 문장별 판정\n",
          "| # | 위치 | 문장 | 경로 → 판정 (누가: 근거) | 톤 (근거) | 목소리 · 정보원 |", "|---|---|---|---|---|---|"]
    for r in rows:
        its = by_sid.get(r["sid"], [])
        chans = [i for i in its if i["channel"]]
        if chans:
            decisions = " / ".join(f"**{X.CHANNEL_NAMES[i['channel']]}** → {ROLE_KO[i['role']]} "
                                   f"({who if i['rule'].startswith('LLM') else '코드'}: "
                                   f"{i['rule'].replace('LLM: ', '답 ')})" for i in chans)
        else:
            decisions = "경로 없음"
        i0 = its[0] if its else None
        tone = f"{i0['tone']} ({i0['tone_rule'].replace('LLM: ', who + ': ')})" if i0 else "-"
        voice = (i0["voice"] + (f" · {i0['source']}" if i0["source"] else "") + (" · 실명" if i0["named"] else "")) if i0 else "-"
        md.append(f"| {r['sid']} | {POS_KO[r['pos']]} | {r['text']} | {decisions} | {tone} | {voice} |")
    md += [f"\n## 3. {who}에 보낸 질문과 답\n", "| # | 경로 | 질문 | 답 |", "|---|---|---|---|"]
    md += [f"| {i['sid']} | {X.CHANNEL_NAMES.get(i['channel'], '-')} | {a['question']} | **{a['answer']}** |"
           for i, a in asked]
    return "\n".join(md)


REASON_KO = {"focus": "초점 근거", "focus_tone": "초점의 톤", "tone_contrast": "다른 기사와 톤이 갈림"}


def app_view(output: dict, names: dict, shown: list) -> str:
    """economic_output.json as the app would show it: header chip, body highlights, the comparison section."""
    cn = X.CHANNEL_NAMES
    by = lambda d: "Opus" if "opus" in d else d.replace("llm:", "") if d.startswith("llm:") else d.replace("code:", "코드 ")  # noqa: E731
    md = [f"# 앱에 보이는 경제 관점 · 사건 «{output['event']['label']}»\n"]
    for k in shown:
        a = output["articles"][k]
        ctx = a["economic_context"]
        tones = {cn[c]: t for c, t in ctx["tone"].items() if c in ctx["focus"]}
        tone = next(iter(set(tones.values()))) if len(set(tones.values())) == 1 else \
            " · ".join(f"{c} {t}" for c, t in tones.items())
        md += [f"\n## {names[k]}\n", f"제목: {a['title']}\n",
               f"**헤더 칩** `[경제 관점] {' · '.join(cn[c] for c in ctx['focus']) or '없음'}`  `[톤] {tone or '-'}`\n",
               f"본문 경제 하이라이트 {len(ctx['evidence'])}개\n",
               "| 위치 | 문장 | 칩 | 고른 이유 | 목소리 · 정보원 | 누가 정했나 (역할 / 톤) |", "|---|---|---|---|---|---|"]
        for e in ctx["evidence"]:
            where = "제목" if e["where"] == "title" else f"S{e['sentence_index']}"
            voice = e["voice"] + (f" · {e['source']}" if e["source"] else "") + (" · 실명" if e["named"] else "")
            md.append(f"| {where} | {e['text']} | [{' · '.join(cn[c] for c in e['channels'])} · {e['tone']}] | "
                      f"{', '.join(REASON_KO[r] for r in e['reasons'])} | {voice} | "
                      f"{by(e['decided_by']['role'])} / {by(e['decided_by']['tone'])} |")
        if ctx["numbers"]:
            md.append("\n숫자: " + "; ".join(f"{n['indicator']} {n['value']}" + (f"({'·'.join(n['basis'])})" if n["basis"] else "")
                                            for n in ctx["numbers"]))
    md += ["\n## 비교 시트 · 이 사건의 경제 관점\n", "| 항목 | 기사별 내용 |", "|---|---|"]
    for c in output["economic_comparison"]:
        if c["type"] == "focus":
            md.append("| 초점 | " + "<br>".join(f"{names[s['article']]}: {' · '.join(cn[x] for x in s['channels'])}"
                                                for s in c["sides"]) + " |")
        elif c["type"] == "tone":
            md.append(f"| 같은 영향, 다른 톤 · {cn[c['channel']]} | " + "<br>".join(
                f"{names[s['article']]} **{s['tone']}**" + (f" «{s['text']}»" if s["text"] else "") for s in c["sides"]) + " |")
        elif c["type"] == "sources":
            md.append("| 누구의 말로 | " + "<br>".join(
                f"{names[s['article']]}: " + (" · ".join(f"{x} {n}" for x, n in sorted(s["counts"].items(), key=lambda x: -x[1]))
                                              or "없음") for s in c["sides"]) + " |")
        else:
            md.append(f"| 숫자 · {c['indicator']} | " + "<br>".join(
                f"{names[s['article']]}: " + ", ".join(v["value"] + (f"({'·'.join(v['basis'])})" if v["basis"] else "")
                                                       for v in s["values"]) for s in c["sides"]) + " |")
    return "\n".join(md)


# ---------- CLI ----------
PUBLISHER_KO = {"Yonhap News Agency": "연합뉴스", "Newsis": "뉴시스", "Korea Economic Daily": "한국경제"}


def main() -> None:
    p = argparse.ArgumentParser()
    p.add_argument("--golden", required=True)
    p.add_argument("--articles", required=True)
    p.add_argument("--out", required=True)
    p.add_argument("--llm", default=None, help="model for the abstained closed questions, e.g. claude-opus-5-5")
    p.add_argument("--article", default=None, help="article ids (comma separated) to ask the model about and report")
    args = p.parse_args()
    golden = json.loads(Path(args.golden).read_text(encoding="utf-8"))
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    event_day = int(golden["event"]["event_date"][-2:])
    rows, names, titles = {}, {}, {}
    for g in golden["articles"]:
        a = json.loads((Path(args.articles) / f"{g['id']}.json").read_text(encoding="utf-8"))
        rows[g["id"]] = prep(a)
        names[g["id"]] = f"{g['id']} {a.get('publisher') or PUBLISHER_KO.get(g['publisher'], g['publisher'])}"
        titles[g["id"]] = rows[g["id"]][0]["text"]
    core = event_core(rows)
    act = core["act"] or event_terms(rows)[0]
    actor = sorted(set(core["actor"]) | set(event_terms(rows)[1]))
    label = core["line"] or " ".join(act[:2])
    items = {k: analyze_article(r, act, actor, event_day, label) for k, r in rows.items()}
    code_roles = {k: Counter(i["role"] for i in v if i["channel"]) for k, v in items.items()}
    picked = args.article.split(",") if args.article else []
    llm_seconds = {}
    if args.llm:
        import time
        for k in picked or list(items):
            started = time.monotonic()
            ask_fallback(items[k], label, args.llm, out / "llm" / k)
            llm_seconds[k] = round(time.monotonic() - started)
    profiles = {k: profile(v) for k, v in items.items()}
    for k in picked:
        (out / f"{k}_report.md").write_text(article_report(
            names[k], rows[k], items[k], profiles[k], act, actor, code_roles[k], args.llm, llm_seconds.get(k)),
            encoding="utf-8")
    comparison = compare(profiles, items, act)
    lines = comparison_lines(comparison, names)
    contrast = {k: [c["channel"] for c in comparison if c["type"] == "tone" and any(s["article"] == k for s in c["sides"])]
                for k in items}
    output = {"event": {"act": act, "actor": actor, "label": label}, "channel_names": X.CHANNEL_NAMES,
              "articles": {k: {"name": names[k], "title": titles[k], "economic_context": economic_context(
                  items[k], profiles[k], contrast[k], act, args.llm)} for k in items},
              "economic_comparison": comparison}
    (out / "economic_output.json").write_text(json.dumps(output, ensure_ascii=False, indent=1), encoding="utf-8")
    (out / "app_view.md").write_text(app_view(output, names, picked or list(items)), encoding="utf-8")
    (out / "result.json").write_text(json.dumps({"act": act, "actor": actor, "event_line": core["line"],
                                                 "items": items, "profiles": profiles},
                                                ensure_ascii=False, indent=1), encoding="utf-8")

    md = [f"# 경제 분석 v0 (코드만) · 사건(행위) {act} · 주체 {actor}\n"]
    total = Counter()
    for k, its in items.items():
        md.append(f"\n## {names[k]}\n\n| 문장 | 위치 | 경로 | 판정 | 규칙 | 톤 | 목소리·정보원 | 문장 |\n"
                  "|---|---|---|---|---|---|---|---|")
        for i in its:
            ch = X.CHANNEL_NAMES.get(i["channel"], "-") + ("(?)" if i["channel_how"] == "ambiguous" else "")
            src = i["voice"] + (f"·{i['source']}" if i["source"] else "") + ("·실명" if i["named"] else "")
            md.append(f"| {i['sid']} | {POS_KO[i['pos']]} | {ch} | {ROLE_KO[i['role']]} | {i['rule']} | {i['tone']} | "
                      f"{src} | {i['text'][:60]} |")
            if i["channel"]:
                total["all"] += 1
                total["abstain_role"] += i["role"] == "abstain"
                total["abstain_channel"] += i["channel_how"] == "ambiguous"
                total["abstain_tone"] += i["tone"] == "기권"
                total[i["role"]] += 1
        pr = profiles[k]
        md.append(f"\n초점: {[X.CHANNEL_NAMES[c] for c in pr['focus']]} · 톤: "
                  f"{ {X.CHANNEL_NAMES[c]: t for c, t in pr['tone'].items()} } · 정보원: {pr['sources']}")
    md.append("\n## 기사 간 비교\n")
    md += [f"- {l}" for l in lines]
    queue = [(k, i) for k, its in items.items() for i in its if i["role"] == "abstain"]
    md.append(f"\n## LLM에 보낼 질문 ({len(queue)}건)\n")
    md += [f"- {k} {i['sid']} «{i['text'][:50]}» → {i['question']}" for k, i in queue]
    (out / "pipeline_view.md").write_text("\n".join(md), encoding="utf-8")

    by_code = sum(n for c in code_roles.values() for r, n in c.items() if r != "abstain")
    print(f"event act {act} actor {actor}")
    print(f"(sentence, channel) candidates {total['all']}: role by code {by_code} ({by_code / max(total['all'], 1):.0%}),"
          f" still open after LLM {total['abstain_role']}, channel abstain {total['abstain_channel']},"
          f" tone abstain {total['abstain_tone']}, LLM seconds {llm_seconds}")
    for k, pr in profiles.items():
        print(f"{names[k]}: focus {[X.CHANNEL_NAMES[c] for c in pr['focus']]} "
              f"tone { {X.CHANNEL_NAMES[c]: t for c, t in pr['tone'].items()} } sources {pr['sources']}")
    print("\n".join(lines))


if __name__ == "__main__":
    main()
