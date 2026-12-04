"""Economic lens v3, title first: what the event is, what each article puts in front of it, how the other outlets
differ. All code, in the articles' own words; econ_pipeline's sentence judgments (a model only answered the closed
questions the rules left open) are used only for the evaluated sentences of the article's front.

  event      the clause most titles share (econ_pipeline.event_core): '은행 대출 연체율 0.59%'
  view       a title or subtitle clause, or a phrase of an evaluated front sentence, with
             channels   the channel terms in it, else those of another title clause, else the event's
             stance     우려 / 기대 / 제한적 from explicit evaluative words only, else 관측
             direction  for 관측: the last change or record word (↑ 오르다·회복·최고, ↓ 하락·최저, ↕ 출렁)
  view 1     a title clause that is not the event clause: evaluated, then with a direction, then one with its own
             channel; else the event clause when it adds words of its own with a direction; else the event clause with
             any change; else an evaluated subtitle or front sentence; else a subtitle with a direction
  view 2     the title's other clause with a stance or direction (its second fact); else an evaluated subtitle or
             front sentence, else a subtitle with a direction, either on another channel or with another stance or
             direction than view 1
  front      the first five body sentences after the subtitles, or a later one that names the event on its channel
  contrast   per channel, each outlet's first view on it (its stance, or the direction of an unevaluated one);
             the channels where two outlets take different stances or report different directions

  python econ_lens.py <econ output dir> <articles dir> <event json>
"""
import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path[:0] = [str(HERE), str(HERE / "article")]
import econ_lexicon as X  # noqa: E402
from econ_pipeline import channel_spans, event_core, prep, tone_of  # noqa: E402

sys.stdout.reconfigure(encoding="utf-8")

EVALUATED = ("우려", "기대", "제한적")
NOUN_TRIGGERS = ("우려", "기대", "부담", "압력", "위험", "불안", "리스크", "효과", "영향", "호재", "악재", "한계", "관망",
                 "경계")
PARTICLE = re.compile(r"(?:으로|로|에서|에는|에도|에|은|는|이|가|을|를|도|만|과|와|의)$")
BOUNDARY = set(" \t,.…'\"“”‘’()[]·")
MAX_PHRASE = 40
FRONT = 5


def direction_in(text: str, skip: list | None = None) -> str | None:
    """The last change or record word, outside the given spans (the event's own act)."""
    hits = [(m.start(), d) for d, ws in (("up", X.UP), ("down", X.DOWN), ("swing", X.SWING)) for w in ws
            for m in re.finditer(re.escape(w), text) if not any(a <= m.start() < b for a, b in skip or [])]
    return max(hits)[1] if hits else None


def channels_in(text: str) -> list:
    return list(dict.fromkeys(s[2] for s in channel_spans(text)))


# ---------- title and subtitle clauses ----------
def clause_view(u: dict, inherit: list) -> dict:
    tone, _ = tone_of(u["text"])
    stance = tone if tone in EVALUATED else "관측"
    own = channels_in(u["text"])
    return {"channels": (own or inherit)[:2], "own_channel": bool(own), "stance": stance,
            "direction": None if stance in EVALUATED else direction_in(u["text"]), "phrase": u["text"],
            "sid": u["sid"], "level": u["level"], "phrase_in_sentence": [u["a"], u["b"]]}


def restates_event(ts: dict, shared: set) -> bool:
    """A clause with two shared words and no word of its own (numbers aside) says only the event."""
    return sum(t in shared for t in ts) >= 2 and not any(t not in shared and not t[0].isdigit() for t in ts)


# ---------- evaluated front sentences ----------
def phrase_of(text: str, channel: str, stance: str) -> tuple[str, int, int] | None:
    """The article's words for an evaluated view: from the channel term (the whole word, with the terms coordinated
    with it) to the last evaluative word of that stance, inside the quote when quoted; verbs run to the end of the
    word and take a following 것/수, nouns drop their particle."""
    spans = [s for s in channel_spans(text) if s[2] == channel]
    if not spans or stance not in X.TONE:
        return None
    regions, opened = [], None
    for m in re.finditer(r"[\"“”]", text):
        if opened is None:
            opened = m.end()
        else:
            regions.append((opened, m.start()))
            opened = None
    words = X.TONE[stance] + (X.EASED if stance == "기대" else ())
    best = None
    for w in words:
        for m in re.finditer(re.escape(w), text):
            region = next(((a, b) for a, b in regions if a <= m.start() < b), (0, len(text)))
            before = [s for s in spans if region[0] <= s[0] and s[1] <= m.start()]
            if not before:
                continue
            start = before[-1][0]
            for s in reversed(channel_spans(text)):  # the coordinated group ('소비·투자', '집값과 가계부채')
                if s[1] <= start and re.fullmatch(r"\s*(과|와|및|·|,)\s*", text[s[1]:start]) and s[0] >= region[0]:
                    start = s[0]
                elif s[1] <= start:
                    break
            while start > region[0] and text[start - 1] not in BOUNDARY:  # the whole word ('호실적', not '실적')
                start -= 1
            end = m.end()
            if w not in NOUN_TRIGGERS:
                nxt = re.search(r"[\s,.…'\"“”)(\[\]]", text[end:])
                end = end + (nxt.start() if nxt else len(text) - end)
                tail = re.match(r"\s(것|수)(?=[\s,.이을은가])", text[end:])
                if tail:
                    end += tail.end()
            if best is None or (m.start(), -start) > best[0]:
                best = ((m.start(), -start), start, end)
    if best is None:
        return None
    _, start, end = best
    phrase = text[start:end]
    if any(PARTICLE.sub("", phrase).endswith(n) for n in NOUN_TRIGGERS):
        phrase = PARTICLE.sub("", phrase)
    phrase = re.sub(r"\([^)]*\)$", "", phrase).strip(" ,.…'\"“”")
    return (phrase, start, start + len(phrase)) if phrase else None


def front_views(rows: list, items: list, event_channels: list) -> list[dict]:
    """Evaluated effect sentences of the front (the first FRONT body sentences after the subtitles), or later ones
    that name the event on its channel; in text order, short phrases only."""
    body = [r["sid"] for r in rows[1:] if not r["sub_end"]]
    front = set(body[:FRONT])
    out = []
    for i in items:
        if not i["channel"] or not i["role"].startswith("effect") or i["tone"] not in EVALUATED or i["sid"] == "T0":
            continue
        if i["sid"] not in front and not (i["signals"]["link"] == "strong" and i["channel"] in event_channels):
            continue
        got = phrase_of(i["text"], i["channel"], i["tone"])
        if not got or len(got[0]) > MAX_PHRASE:
            continue
        chans = [i["channel"]] + [c for c in channels_in(got[0]) if c != i["channel"]]
        out.append({"channels": chans[:2], "own_channel": True, "stance": i["tone"], "direction": None,
                    "phrase": got[0], "sid": i["sid"], "level": "body", "phrase_in_sentence": [got[1], got[2]]})
    order = {sid: n for n, sid in enumerate(r["sid"] for r in rows)}
    return sorted(out, key=lambda v: (order[v["sid"]], len(v["phrase"])))


# ---------- views ----------
def key(v: dict) -> tuple:
    return v["channels"][0] if v["channels"] else None, v["stance"], v["direction"]


def views_of(k: str, rows: list, items: list, core: dict, event_channels: list, focus: list) -> list[dict]:
    units, toks = core["units"][k], core["tokens"][k]
    shared, core_i, act = set(core["shared"]), core["core"].get(k), core["act"]
    title = [(i, u) for i, u in enumerate(units) if u["level"] == "title"]
    title_own = next((channels_in(u["text"]) for i, u in title if i != core_i and channels_in(u["text"])), None) \
        or next((channels_in(u["text"]) for _, u in title if channels_in(u["text"])), None)
    inherit = title_own or event_channels or focus
    t_eval, t_dir, t_own, core_any = [], [], [], []
    for i, u in title:
        v = clause_view(u, inherit)
        if i == core_i:
            own_words = any(t not in shared and not t[0].isdigit() for t in toks[i])
            act_spans = [(m.start(), m.end()) for t in act for m in re.finditer(re.escape(t), u["text"])]
            if own_words and v["stance"] in EVALUATED:
                t_eval.append(v)
            elif own_words and direction_in(u["text"], act_spans):
                t_dir.append(v)
            elif v["stance"] in EVALUATED or v["direction"]:
                core_any.append(v)
            continue
        (t_eval if v["stance"] in EVALUATED else t_dir if v["direction"] else t_own if v["own_channel"] else []).append(v)
    s_eval, s_dir = [], []
    for i, u in enumerate(units):
        if u["level"] != "sub" or i == core_i or restates_event(toks[i], shared):
            continue
        v = clause_view(u, channels_in(u["text"]) or inherit)
        (s_eval if v["stance"] in EVALUATED else s_dir if v["direction"] else []).append(v)
    b_eval = front_views(rows, items, event_channels)

    first = (t_eval + t_dir + t_own + core_any + s_eval + b_eval + s_dir)[:1]
    if not first:
        return []
    v1 = first[0]
    differs = [v for v in t_eval + t_dir + s_eval + b_eval if v is not v1 and key(v) != key(v1)
               and v["phrase"] != v1["phrase"]]
    rest = [v for v in s_dir if key(v) != key(v1)]
    title_next = [v for v in t_eval + t_dir if v is not v1 and v["phrase"] != v1["phrase"]]
    second = (title_next + [v for v in differs if v not in title_next] + rest)[:1]
    return [v1] + second


def label(v: dict) -> str | None:
    return v["stance"] if v["stance"] in EVALUATED else {"up": "↑", "down": "↓", "swing": "↕"}.get(v["direction"])


def contrasts(views: dict) -> list[dict]:
    by = {}
    for k, vs in views.items():
        for v in vs:
            if label(v):
                for c in v["channels"]:
                    by.setdefault(c, {}).setdefault(k, label(v))
    # stances differ, or directions differ ('기대' next to '↑' is agreement, not a contrast)
    return [{"channel": c, "sides": s} for c, s in by.items()
            if any(len({x for x in s.values() if (x in EVALUATED) == fam}) > 1 for fam in (True, False))]


# ---------- the simple lens: the event as a keyword, each article's view ----------
EVENT_NOUNS = ("인하", "인상", "동결", "전망", "발표", "결정", "시행", "도입", "확대", "축소", "완화", "강화", "상향",
               "하향", "회복", "붕괴", "돌파")
LABEL = {"up": "상승", "down": "하락", "swing": "등락", None: "중립"}


def event_keyword(line: str, others: list) -> str:
    """The event line's keywords, word by word: actor, channel or indicator terms, the act noun and a level name
    ('5100선'), with the value written right after the indicator; framing words ('또 역대 최대') and other amounts
    are left out. When the line has no value, the value another article's event clause writes after the same
    indicator is taken ('가계빚 또 역대 최대' + '가계빚 2030조원 …' -> '가계빚 2030조원').
    '한은, 기준금리 2.50%로 0.25%p 인하' -> '한은 기준금리 2.50%로 인하'."""
    from econ_pipeline import ACT_STOP
    terms = [t for ts in X.CHANNEL_TERMS.values() for t in ts] + list(X.INDICATORS)
    actors = [w.lower() for w in X.ACTOR_HINTS + X.SOURCES["해외당국"] + X.SOURCES["한국은행"]]

    def kind(word: str) -> str | None:
        w = word.strip(" ,.:'\"‘’“”")
        if not w or w in X.FRAMING or w in ACT_STOP or w == "韓":
            return None
        if w[0].isdigit():
            return "level" if re.fullmatch(r"\d+선", w) else "value"
        if any(m in w for m in X.CHANNEL_MASK) and not any(i in w for i in X.INDICATORS):  # '호실적' is not '실적'
            return None
        if any(t in w for t in terms):
            return "indicator"
        if any(a in w.lower() for a in actors) or any(e in w for e in EVENT_NOUNS):
            return "word"
        return None

    def keep(text: str) -> list:
        out, prev = [], None
        for word in text.split():
            k = kind(word)
            if k in ("indicator", "word", "level") or (k == "value" and prev == "indicator"):
                out.append((k, word.strip(" ,.:'\"‘’“”")))
            prev = k
        return out

    words = keep(line)
    if words and not any(k in ("value", "level") for k, _ in words):
        indicators = [w for k, w in words if k == "indicator"]
        for other in others:
            got = keep(other)
            value = next((got[n + 1][1] for n, (k, w) in enumerate(got[:-1])
                          if k == "indicator" and w in indicators and got[n + 1][0] == "value"), None)
            if value:
                n = max(i for i, (k, w) in enumerate(words) if k == "indicator") + 1
                words.insert(n, ("value", value))
                break
    return " ".join(dict.fromkeys(w for _, w in words)) or line


def simple_views(vs: list) -> list[dict]:
    """The headline view, and the second view only when it adds an evaluation of another stance."""
    out = vs[:1] + [v for v in vs[1:2] if v["stance"] in EVALUATED and v["stance"] != vs[0]["stance"]]
    return [{"phrase": v["phrase"], "label": v["stance"] if v["stance"] in EVALUATED else LABEL[v["direction"]],
             "sid": v["sid"], "phrase_in_sentence": v["phrase_in_sentence"]} for v in out]


def main() -> None:
    econ_dir, articles_dir, golden = Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3])
    result = json.loads((econ_dir / "result.json").read_text(encoding="utf-8"))
    out = json.loads((econ_dir / "economic_output.json").read_text(encoding="utf-8"))["articles"]
    names = {k: v["name"].split(" ", 1)[1] for k, v in out.items()}
    g = json.loads(golden.read_text(encoding="utf-8"))
    rows_by = {a["id"]: prep(json.loads((articles_dir / f"{a['id']}.json").read_text(encoding="utf-8")))
               for a in g["articles"]}
    core = event_core(rows_by)
    event_channels = channels_in(core["line"])
    views = {k: views_of(k, rows_by[k], result["items"][k], core, event_channels, result["profiles"][k]["focus"])
             for k in rows_by}
    lens = {"event": core["line"], "event_channels": event_channels, "views": views, "contrasts": contrasts(views)}
    (econ_dir / "lens_v3.json").write_text(json.dumps(lens, ensure_ascii=False, indent=1), encoding="utf-8")

    cn = X.CHANNEL_NAMES
    where = {"title": "제목", "sub": "부제", "body": "본문"}
    md = ["# Economic lens v3 (제목 우선)\n", f"**사건** {core['line']}\n",
          "| 기사 | 제목 | 경로 | 이 기사의 시각 (기사 문구) | 평가 | 위치 |", "|---|---|---|---|---|---|"]
    for k, vs in views.items():
        for n, v in enumerate(vs):
            md.append(f"| {names[k] if n == 0 else ''} | {rows_by[k][0]['text'] if n == 0 else ''} | "
                      f"{' · '.join(cn[c] for c in v['channels'])} | «{v['phrase']}» | {label(v) or '관측'} | "
                      f"{where[v['level']]} {v['sid']} |")
    md.append("\n**제목이 앞세운 경로** " + " · ".join(
        f"{names[k]} {'·'.join(cn[c] for c in vs[0]['channels'])}" for k, vs in views.items() if vs))
    md.append("\n**같은 경로, 다른 시각**\n")
    md += [f"- {cn[c['channel']]}: " + " ↔ ".join(f"{names[k]} {s}" for k, s in c["sides"].items())
           for c in lens["contrasts"]] or ["- 없음"]
    (econ_dir / "lens_v3.md").write_text("\n".join(md), encoding="utf-8")

    keyword = event_keyword(core["line"], [core["units"][k][i]["text"] for k, i in core["core"].items()])
    simple = {"event": keyword, "articles": {k: {"publisher": names[k], "views": simple_views(vs)}
                                             for k, vs in views.items() if vs}}
    (econ_dir / "lens_simple.json").write_text(json.dumps(simple, ensure_ascii=False, indent=1), encoding="utf-8")
    sm = [f"**사건** {keyword}\n", "| 언론사 | 이 기사는 이렇게 봐요 |", "|---|---|"]
    sm += [f"| {a['publisher']} | " + " · ".join(f"«{v['phrase']}» {v['label']}" for v in a["views"]) + " |"
           for a in simple["articles"].values()]
    (econ_dir / "lens_simple.md").write_text("\n".join(sm), encoding="utf-8")
    print("\n".join(sm))


if __name__ == "__main__":
    main()
