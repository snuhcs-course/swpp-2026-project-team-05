"""Code-only signals for choosing comparison articles that look at one event from different sides (no model calls).

For a search result (title + description, as Naver returns them) it reads:

  outlet   the Naver outlet id in the link -> an outlet group (wire, broadcast, two groups of national dailies,
           internet, economy, regional, other). Used only to spread the choice; never shown.
  voices   whose words the title carries: the actor before a quotation mark ("與 '…'", "노동계 '…'"), mapped to an
           actor group (ruling party, opposition, government, court, labor, business, civic, expert); an unknown
           speaker stays as its own name
  frame    the angle the title and description take, by a small generic frame lexicon (law, political fight,
           responsibility, economy, citizens affected, safety and environment, labor, policy process, region);
           the frame with the most hits, title hits counted twice
  kind     opinion (사설, 칼럼, 시론, 기자수첩 …), analysis (해설, 분석, '왜', '해법은', '?') or report
  tone     criticism words versus approval words in the title and description: critical / approving / none

Filters (also code only): the event terms (the source analysis' event query) must appear, a date window around the
source, one article per outlet, no photo or breaking-news stubs, no copy of a wire story under another outlet's
name, no near-identical title.
"""
import re
from datetime import datetime, timedelta
from email.utils import parsedate_to_datetime

GROUPS = {
    "wire": ["001", "003", "421"],
    "broadcast": ["056", "214", "055", "052", "437", "057", "448", "449", "422", "374", "215"],
    "daily_a": ["023", "025", "020", "021", "022", "005"],
    "daily_b": ["028", "032", "469", "081"],
    "internet": ["047", "002", "006", "079", "119", "607"],
    "economy": ["015", "009", "011", "008", "018", "277", "014", "016", "029", "030", "366", "031", "648"],
    "regional": ["087", "088", "082", "656", "666", "654", "658"],
}
GROUP_OF = {oid: g for g, oids in GROUPS.items() for oid in oids}
MAJOR = {oid for g in ("wire", "broadcast", "daily_a", "daily_b", "internet", "economy") for oid in GROUPS[g]}

# Actor groups for the speaker of a quoted title. Party names as of the 2025- government (여 = 민주당).
ACTORS = {
    "ruling": ["여", "與", "여당", "여권", "범여권", "민주", "민주당", "더불어민주당", "정청래", "김민석", "한병도"],
    "opposition": ["야", "野", "야당", "야권", "범야권", "국힘", "국민의힘", "장동혁", "개혁신당", "한동훈", "나경원", "안철수", "오세훈"],
    "minor_party": ["정의당", "진보당", "조국혁신당", "기본소득당", "사회민주당"],
    "government": ["정부", "대통령실", "李", "이 대통령", "이재명", "총리", "장관", "국토부", "고용부", "노동부", "산업부",
                   "기재부", "교육부", "청와대", "당국", "시장", "도지사", "전북도", "서울시", "코레일", "공사", "서울교통공사"],
    "court": ["法", "법원", "재판부", "판사", "검찰", "특검", "대법"],
    "labor": ["노조", "노총", "노동계", "양대노총", "민주노총", "한국노총", "노동자", "철도노조", "전국철도노조"],
    "business": ["경영계", "재계", "경총", "업계", "산업계", "기업", "경제계", "대한상의", "경제단체"],
    "civic": ["시민단체", "환경단체", "시민", "주민", "승객", "학부모", "수험생", "참여연대", "원고"],
    "expert": ["전문가", "교수", "학계", "연구원"],
}
ACTOR_OF = {name: g for g, names in ACTORS.items() for name in names}

FRAMES = {
    "law": ["판결", "무죄", "유죄", "재판", "법원", "위법", "혐의", "기소", "항소", "상고", "소송", "선고", "판사", "취소"],
    "political_fight": ["반발", "공방", "충돌", "탄핵", "정치보복", "공세", "여야", "논평", "규탄", "맹공", "정쟁", "내란"],
    "responsibility": ["책임", "책임론", "사과", "사퇴", "경질", "문책", "단죄", "징계"],
    "economy": ["예산", "비용", "손실", "일자리", "경쟁력", "투자", "경제", "산업", "매출", "시공사", "사업비"],
    "citizens": ["불편", "혼잡", "지연", "출근", "출퇴근", "승객", "시민", "수험생", "피해", "차질", "느려"],
    "safety_env": ["안전", "사고", "생태", "환경", "조류", "오염", "갯벌", "철새", "인력 충원", "2인1조"],
    "labor": ["노동", "근로", "노동자", "52시간", "근로시간", "임금", "처우", "노동특례", "사회적 대화", "과로"],
    "policy": ["계획", "정책", "특례", "법안", "제도", "개정", "추진", "기본계획", "부지", "입지", "특구"],
    "region": ["지역", "전북", "대구", "균형발전", "지자체", "도민", "새만금 개발"],
}
OPINION = re.compile(r"\[(사설|칼럼|시론|기자수첩|데스크|기고|논설|취재수첩|특파원|오늘과 내일|여적|만물상|천자칼럼|"
                     r"[^\]]*칼럼[^\]]*|[^\]]*의 [^\]]+)\]|^사설|사설\s*[:：]|【")
ANALYSIS = re.compile(r"\[(분석|해설|이슈|뉴스\+|팩트체크|뉴스분석|이슈분석|기획)[^\]]*\]|왜\b|해법은|\?$|…\?|진단")
STUB = re.compile(r"\[[^\]]*(포토|사진|영상|속보|그래픽|인사|부고|날씨|헤드라인|이 시각|브리핑)[^\]]*\]|^\(?포토\)?|^속보|"
                  r"송고기사|LIST|外$|주요\s*뉴스|조간\s*브리핑|모닝\s*브리핑")
CRITICAL = ["비판", "우려", "반발", "논란", "졸속", "부실", "규탄", "퇴행", "반역", "악몽", "경고", "제동", "질타", "역풍",
            "꼼수", "위법", "책임론", "실패", "혼란", "불편"]
APPROVING = ["환영", "기대", "성과", "호평", "당연", "정당성", "지지", "찬성", "숨통", "다행", "안도", "탄력"]
WIRE_LINE = re.compile(r"^\s*[\(\[]\s*[가-힣]+\s*=\s*(연합뉴스|뉴스1|뉴시스)\s*[\)\]]")
WIRE_NAME = {"연합뉴스": "001", "뉴시스": "003", "뉴스1": "421"}
QUOTED = re.compile(r"[\"“”‘’'「]([^\"“”‘’'「」]{2,})[\"“”‘’'」]")
PARTICLE = re.compile(r"(은|는|이|가|도|의|에|에게|측|쪽|선|서|,)$")


def oid_of(link: str) -> str:
    m = re.search(r"/article/(\d{3})/", link or "")
    return m.group(1) if m else ""


def group_of(oid: str) -> str:
    return GROUP_OF.get(oid, "other")


ROLES = {"도당", "시당", "대변인", "수석대변인", "원내대표", "대표", "의원", "위원장", "측", "지도부",
         "일제히", "모두", "또", "잇따라", "강력", "반발", "발끈"}


def actor(word: str) -> str:
    word = word.strip("·…, ")
    for w in (word, PARTICLE.sub("", word)):  # '전북도' before '전북' (도 is also a particle)
        for name, g in sorted(ACTOR_OF.items(), key=lambda x: -len(x[0])):
            if w == name or w.endswith(name) and len(name) >= 2:
                return g
    return ""


def voices(title: str) -> set:
    """Speakers of quoted words in the title: the word right before an opening quote (or right after a closing quote
    as in '"…" 국힘'); a known actor gives its group, a 2-4 letter name before a speech-like quote (8+ letters) stays
    as that name. Quoted terms ('계엄 해제 방해') with no speaker give nothing."""
    found = set()
    for m in QUOTED.finditer(title):
        rest = title[m.end():]
        if re.match(r"\s*[가-힣0-9A-Za-z]", rest) and not re.match(r"\s*(라며|며|고|라고|이라며|이라고|vs|VS)", rest) \
                and len(rest.strip()) > 0 and not re.match(r"\s*[가-힣·]{1,6}\s*[\"“‘']", rest):
            continue  # a quoted term inside the sentence ('추경호 '계엄 해제 방해' 1심 무죄'), not speech
        before = re.split(r"[\s…·,]+", title[:m.start()].strip(" …·,"))
        before = [w for w in before if w]
        after = [w for w in re.split(r"[\s…·,]+", title[m.end():]) if w]
        speech = len(m.group(1)) >= 8
        word = before[-1] if before else ""
        if word.strip("·…, ") in ROLES and len(before) >= 2:
            word = before[-2]  # '정의당 도당 "…"', '국민의힘 대변인 "…"'
        g = actor(word)
        if not g and not before and after:
            g = actor(after[0])
        lead = re.match(r"([가-힣·與野法李]{1,6})\s*,", title)
        if not g and not re.fullmatch(r"[가-힣]{2,4}", PARTICLE.sub("", word) or "-") and lead:
            word = lead.group(1)  # '안철수, 추경호 무죄에 "…"': the speaker opens the title
            g = actor(word)
        if g:
            found.add(g)
        elif speech and re.fullmatch(r"[가-힣]{2,4}", PARTICLE.sub("", word)):
            found.add("name:" + PARTICLE.sub("", word))
    return found


def frame_counts(title: str, description: str, skip=frozenset()) -> dict:
    counts = {}
    for frame, words in FRAMES.items():
        n = sum(2 * title.count(w) + description.count(w) for w in words if w not in skip)
        if n:
            counts[frame] = n
    return counts


def frame(title: str, description: str, skip=frozenset()) -> str:
    counts = frame_counts(title, description, skip)
    return max(counts, key=counts.get) if counts else ""


def event_words(rows: list, share: float = 0.4) -> set:
    """Frame words that most of the pool shares describe the event itself, not an angle on it."""
    words = {w for ws in FRAMES.values() for w in ws}
    n = max(1, len(rows))
    return {w for w in words
            if sum(w in r.get("title", "") + " " + r.get("description", "") for r in rows) / n >= share}


def kind(title: str) -> str:
    if OPINION.search(title):
        return "opinion"
    if ANALYSIS.search(title):
        return "analysis"
    return "report"


def tone(title: str, description: str) -> str:
    text = title + " " + description
    c = sum(text.count(w) for w in CRITICAL)
    a = sum(text.count(w) for w in APPROVING)
    return "critical" if c > a else "approving" if a > c else ""


def event_terms(event_query: str) -> list:
    return [t for t in event_query.split() if len(t) >= 2 or t.isdigit()]


def term_hit(term: str, text: str) -> bool:
    text = re.sub(r"\s+", "", text)
    if term in text:
        return True
    return len(term) >= 4 and term[:3] in text


def relevance(terms: list, title: str, description: str) -> tuple:
    text = title + " " + description
    hits = [t for t in terms if term_hit(t, text)]
    in_title = [t for t in terms if term_hit(t, title)]
    return len(hits) / max(1, len(terms)), len(in_title)


def published(value: str):
    try:
        if re.match(r"\d{4}-\d{2}-\d{2}", value or ""):
            return datetime.strptime(value[:16], "%Y-%m-%d %H:%M")
        return parsedate_to_datetime(value).replace(tzinfo=None)
    except (TypeError, ValueError):
        return None


def grams(text: str) -> set:
    t = re.sub(r"\s+", "", text)
    return {t[i:i + 2] for i in range(len(t) - 1)}


def similar(a: str, b: str) -> float:
    x, y = grams(a), grams(b)
    return len(x & y) / max(1, len(x | y))


def signals(row: dict, skip=frozenset()) -> dict:
    title, desc = row.get("title", ""), row.get("description", "")
    oid = oid_of(row.get("link", ""))
    return {"oid": oid, "group": group_of(oid), "major": oid in MAJOR, "voices": voices(title),
            "frame": frame(title, desc, skip), "kind": kind(title), "tone": tone(title, desc)}


def candidate_pool(rows: list, source: dict, terms: list, *, days: int = 3, report=None) -> tuple:
    """Filter and dedupe search rows. Returns (pool, event words); each kept row gets 'signals' and 'relevance'.
    Several articles of one outlet may stay (an outlet's editorial next to its report); one per outlet is enforced
    when choosing."""
    source_oid = oid_of(source.get("url", ""))
    start = published(source.get("published_at", ""))
    drop = {"no_naver_link": 0, "source_outlet": 0, "stub": 0, "off_event": 0, "date": 0, "wire_copy": 0,
            "same_title": 0, "same_link": 0}
    kept, links = [], set()
    rows = sorted(rows, key=lambda r: -relevance(terms, r.get("title", ""), r.get("description", ""))[0])
    for row in rows:
        title, desc = row.get("title", ""), row.get("description", "")
        oid = oid_of(row.get("link", ""))
        reason = None
        share, in_title = relevance(terms, title, desc)
        when = published(row.get("search_provided_at", ""))
        wire = WIRE_LINE.match(desc)
        if row.get("link") in links:
            reason = "same_link"
        elif not oid:
            reason = "no_naver_link"
        elif oid == source_oid:
            reason = "source_outlet"
        elif STUB.search(title):
            reason = "stub"
        elif share < 0.5 or in_title == 0 and share < 0.67:
            reason = "off_event"  # a title may name the actor by role ('산업장관'); then the description must carry more
        elif start and when and abs(when - start) > timedelta(days=days):
            reason = "date"
        elif wire and WIRE_NAME[wire.group(1)] != oid:
            reason = "wire_copy"
        elif similar(title, source.get("title", "")) > 0.6 or any(similar(title, k["title"]) > 0.6 for k in kept):
            reason = "same_title"
        if reason:
            drop[reason] += 1
            continue
        links.add(row.get("link"))
        kept.append({**row, "relevance": share})
    skip = event_words(kept)
    for row in kept:
        row["signals"] = signals(row, skip)
    if report is not None:
        report.update(drop)
    return kept, skip


def diverse_order(source_signals: dict, pool: list, *, limit: int) -> list:
    """Greedy order: the source counts as already chosen; each pick adds what the chosen set lacks. One article per
    outlet."""
    chosen = []
    seen = {"voices": set(source_signals["voices"]), "frames": {source_signals["frame"]} - {""},
            "kinds": {source_signals["kind"]}, "tones": {source_signals["tone"]} - {""},
            "groups": {source_signals["group"]}}
    left = list(pool)
    while left and len(chosen) < limit:
        def score(row):
            s = row["signals"]
            new = s["voices"] - seen["voices"]
            return (3 * any(not v.startswith("name:") for v in new) + 1.5 * (bool(new) and all(
                        v.startswith("name:") for v in new) and not s["voices"] & seen["voices"])
                    + 2 * bool(s["frame"] and s["frame"] not in seen["frames"])
                    + 2 * (s["kind"] != "report" and s["kind"] not in seen["kinds"])
                    + 1 * bool(s["tone"] and s["tone"] not in seen["tones"])
                    + 1 * (s["major"] and s["group"] not in seen["groups"])
                    + 1 * s["major"]
                    + 0.5 * row["relevance"])
        best = max(left, key=score)
        left = [r for r in left if r["signals"]["oid"] != best["signals"]["oid"]]
        best = {**best, "score": score(best)}
        chosen.append(best)
        s = best["signals"]
        seen["voices"] |= s["voices"]
        seen["frames"] |= {s["frame"]} - {""}
        seen["kinds"].add(s["kind"])
        seen["tones"] |= {s["tone"]} - {""}
        seen["groups"].add(s["group"])
    return chosen
