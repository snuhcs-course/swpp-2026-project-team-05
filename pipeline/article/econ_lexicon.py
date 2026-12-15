"""Dictionaries for the code-first economic analysis (econ_pipeline.py). Seeds, not final lists: every list is to be
chosen against the human-labelled gold set (reports/FrameLESS 경제 기사 분석 문헌.md).

Sources of the seeds
  channels   BOK 이슈노트 2022-18 word groups (서범석 2022) and BOK's five transmission channels; exchange rate and
             household credit are ours (not in 2022-18)
  time       HeidelTime-style relative expressions resolved against the event / article date
  modality   G_MODES of the A-G lexicon (1 hearsay, 2 estimate, 3 assertion) plus Kiwi EP / ETM+것
  causal     two tiers after Pitler & Nenkova (2009): certain connectives decide, ambiguous ones go to the model;
             '에 따르면' marks a source, not a cause
  tone       explicit evaluative words only (Shapiro et al.: the tone of the language, not the economic substance);
             change words (오르다, 회복, 최저) give a view's direction, never its stance
  sources    A_GROUPS reporting verbs (A-G lexicon) and title / organisation words after 채영길·장시연 (2018)
"""
from staged_lexicon import A_GROUPS, G_MODES  # noqa: F401  (reused: reporting verbs and modality modes)

CHANNEL_NAMES = {"fx": "환율", "capital_market": "금융시장", "household_credit": "가계대출", "housing": "부동산",
                 "macro_growth": "거시경기·내수", "prices": "물가", "trade": "수출입", "corporate": "기업",
                 "fiscal": "재정", "labor": "고용", "credit_quality": "금융건전성", "monetary_policy": "통화정책"}

# Matched longest first; a matched span hides shorter terms inside it ('대출금리' is not also '금리').
CHANNEL_TERMS = {
    "fx": ("원/달러 환율", "원·달러 환율", "원/달러", "원·달러", "환율", "원화 가치", "원화 약세", "원화 강세", "원화 절하",
           "원화", "달러 강세", "달러 약세", "외환시장", "외환"),
    "capital_market": ("코스피", "코스닥", "주가", "증시", "주식시장", "유가증권시장", "국고채", "채권금리", "채권", "시장금리",
                       "순매수", "순매도", "반도체주", "대형주", "시총 상위주", "삼전닉스", "외인"),
    "household_credit": ("가계대출", "주택담보대출", "주담대", "신용대출", "대출금리", "대출 금리", "대출한도", "대출 규제",
                         "가계부채", "가계빚", "가계 빚", "가계신용", "판매신용", "주택관련대출", "기타대출", "빚투",
                         "이자 부담", "차주", "원화대출", "원화 대출", "대출"),
    "housing": ("집값", "아파트값", "아파트 가격", "주택가격", "주택 가격", "매매가", "전세가", "분양가", "부동산 시장",
                "부동산", "주택 매수", "주택구매", "주택 구매", "아파트", "거래량", "토지거래허가구역", "DSR", "LTV", "청약"),
    "macro_growth": ("경기 부양", "경기부양", "경기", "성장률", "성장", "국내총생산", "GDP", "내수", "민간 소비", "소비",
                     "설비투자", "건설투자", "투자", "소매판매"),
    "prices": ("소비자물가", "기대인플레이션", "인플레이션", "수입물가", "물가"),
    "trade": ("무역수지", "경상수지", "수출", "수입", "관세"),
    "corporate": ("영업이익", "실적", "매출", "자금조달", "회사채"),
    "fiscal": ("추가경정예산", "추경", "재정정책", "재정지출", "재정", "예산", "세수", "세입", "세출", "국채 발행", "재정적자"),
    "labor": ("취업자", "고용", "실업", "채용", "일자리", "임금"),
    # bank loan soundness: delinquency, bad loans and what banks do about them (a release such as 금감원 연체율 현황)
    "credit_quality": ("원화대출 연체율", "원화 대출 연체율", "대출 연체율", "신규 연체율", "연체율", "연체채권", "연체 채권",
                       "연체액", "부실채권", "부실", "건전성", "대손충당금", "충당금", "채무조정", "채권 상·매각", "상·매각",
                       "연체"),
    # the policy stance itself ('통화·재정 긴축', '추가 통화 긴축'); a rate decision is the event, not this channel
    "monetary_policy": ("통화정책", "통화 정책", "통화긴축", "통화 긴축", "통화·", "추가 긴축", "긴축"),
}
# Hidden before channel matching: words that contain a channel term but are not that channel.
CHANNEL_MASK = ("투자자", "투자심리", "투자 심리", "경기도", "기준금리", "수입품", "소비자심리", "호실적", "아시아통화",
                "성장주")
# Terms that count only with a word of their channel in the same sentence: '수입' is income ('수입의 원천') unless the
# sentence is about trade.
CHANNEL_CONTEXT = {"수입": ("수출", "무역", "관세", "통관", "수입액", "수입량")}

DEMONSTRATIVES = ("이번", "이에 따라", "이로 인해", "이 같은", "이같은")
# Anaphors that point back to the previous (event) sentence only at the start of a sentence ('보이는' holds '이는').
INITIAL_ANAPHORS = ("이는", "이에 ", "이로 ", "이 때문에", "이 같은", "이같은")
# The event as a verb phrase, by the act term found in the cluster ('인하' -> '금리를 내리').
EVENT_VERB_PATTERNS = {
    "인하": r"금리[를가만이은는도]?\s*(?:\S+\s){0,2}?(?:내리|내린|내려|내렸|내릴|낮추|낮춰|낮췄|낮춘|낮출)",
    "인상": r"금리[를가만이은는도]?\s*(?:\S+\s){0,2}?(?:올리|올린|올려|올렸|올릴|높이|높인|높였|높일)",
    "동결": r"금리[를가]?\s*(?:\S+\s){0,1}?동결",
}
# Event terms that name the actor, not the act: alone they are a weak link ('한은이 성장률 전망치를 낮췄다').
ACTOR_HINTS = ("은행", "위원회", "금통위", "한은", "금융통화", "정부", "당국")

# Time, relative to the event date (code resolves explicit 'N일' against it).
TIME_PAST = ("지난달", "지난해", "작년", "올해 들어", "그동안", "이미", "앞서", "지난 ", "전 분기", "1분기")
TIME_SAME = ("이날", "장중", "오전", "오후", "현재", "마감", "장 초반", "개장", "같은 시각", "이 시각")
TIME_FUTURE = ("내년", "향후", "앞으로", "오는 ", "하반기", "당분간", "장기적", "연내")

FORECAST_VERBS = ("전망했", "내다봤", "내다보", "예상했", "관측했", "예측했", "점쳤")
ONGOING = ("고 있", "중이다", "중인", "는 중")

CAUSAL_CERTAIN = ("때문에", "로 인해", "으로 인해", "로 인한", "으로 인한", "여파로", "여파에", "영향으로", "영향에",
                  "영향을 받아", "영향이 작용", "탓에", "탓으로", "덕분에", "덕에", "에 힘입어", "계기로",
                  "로 이어졌", "으로 이어졌", "로 이어지", "으로 이어지", "로 이어질", "으로 이어질",
                  "되는 만큼", "하는 만큼", "인 만큼", "한 만큼",
                  # causal verbs: 'X가 Y에 영향을 주다 / 미치다'
                  "영향을 주", "영향을 줄", "영향을 미치", "영향을 미칠", "영향을 끼치", "영향은 크지",
                  # market-report idiom: 'X를 소화하며' = trading on X (our addition, to be audited)
                  "소화하며", "소화하면서")
EFFECT_WORDS = ("영향", "효과", "파급", "여파", "체감")
CAUSAL_AMBIGUOUS = ("면서", "이후", "직후", "가운데", "속에", "에 따라", "반영해", "반영하며")
SOURCE_MARKERS = ("에 따르면",)

# Predicates that state a change, a level move or a market result.
CHANGE = ("오르", "올라", "올랐", "오른", "상승", "내리", "내렸", "내려", "내린", "하락", "떨어", "늘", "증가", "줄", "감소",
          "확대", "축소", "키우", "키웠", "급등", "급락", "반등", "출렁", "둔화", "회복", "악화", "개선", "자극", "부추기",
          "끌어올", "낮추", "낮춰", "높이", "높여", "안정", "뛰", "치솟", "밀려", "약세", "강세", "마감", "마쳤", "반전",
          "유출", "유입", "위축", "활성화", "살리", "살린", "기록", "전환", "상회", "하회", "올라서", "뒷걸음",
          "올리", "올릴", "올려", "깎", "몰려", "몰리", "내려가", "내려왔", "낮아", "높아", "세질", "커질", "커지",
          # market flows
          "순매수", "순매도", "매수", "매도", "우위")

TONE = {
    "우려": ("우려", "불안", "부담", "타격", "위험", "경고", "충격", "악재", "비상", "걱정", "리스크", "압력", "부작용",
           "부추기", "부추길", "걱정거리", "술렁", "경계"),
    "기대": ("기대", "호재", "수혜", "숨통", "청신호", "훈풍", "살린다", "살릴", "살리", "도움이", "활력"),
    "제한적": ("제한적", "제약적", "미미", "일시적", "상쇄", "반감", "한계", "의미가 없", "의미 없", "크지 않", "어렵",
            "어려울", "쉽지 않", "그칠", "관망", "체감효과", "영향을 주지 않", "영향은 없", "영향이 없", "제한될",
            # the event works only on a condition ('…해야 의미 있어')
            "야 의미", "야 효과", "느릴", "더딜", "더디"),
}
# A concern that is eased is the opposite view ('투자 위축 우려를 일부 완화', 'AI 투자 우려 완화').
EASED = ("완화", "해소", "진정", "불식", "누그러", "덜어")
# '기대' after a price or rate is an expectation, not optimism ('주택가격 상승 기대', '금리 인하 기대', '기대인플레이션').
EXPECTATION = r"(?:가격|집값|물가|금리|주가)\s*(?:상승|하락|인상|인하|오름세)?\s*$"
# Negative forms that assert ('이어지지 않겠느냐' = it will go on): not a negation.
RHETORICAL = ("않겠느냐", "않겠냐", "않을까", "않느냐")
# Change words: the direction of a view, never its stance (회복·반등·활성화·하락 are not evaluations). A record
# ('10년 만에 최고', '3년 만에 최저') is a direction too.
UP = ("오르", "올라", "올랐", "오른", "올려", "올렸", "올리", "상승", "증가", "확대", "키우", "키웠", "급등", "반등", "치솟",
      "높아", "높여", "높였", "커지", "커질", "커졌", "오름폭", "올라서", "회복", "개선", "활성화", "몰려", "몰리", "유입",
      "강세", "상향", "끌어올", "탈환", "날았", "웃돌", "상회", "호조", "호황", "최고", "최대", "↑", "자극", "돌파",
      "불어나", "불어났", "늘어", "늘었", "늘고", "늘며")
DOWN = ("내리", "내렸", "내려", "내린", "하락", "떨어", "감소", "축소", "급락", "둔화", "위축", "악화", "낮아", "낮춰",
        "낮췄", "낮추", "유출", "뒷걸음", "깎", "약세", "절하", "하향", "밑돌", "하회", "붕괴", "부진", "침체", "최저",
        "최소", "↓", "뚝", "꺾", "주춤", "줄어", "줄었", "줄면")
# Words that frame a fact rather than state it: left out of the event keyword ('가계빚 또 역대 최대' -> '가계빚').
FRAMING = ("또", "또다시", "역대", "최대", "최고", "최저", "사상", "첫")
SWING = ("출렁", "등락", "혼조", "변동성")
NEGATION = ("지 않", "지 못", "않을", "않는", "않았", "없다", "없고", "없는", "없을", "아니")
DOUBLE_NEGATION = ("없지 않", "없진 않", "않지 않", "아니지 않")
REACH_NEGATION = ("기대에 못 미", "기대에 미치지")
CONTRAST = ("지만", "다만", "그러나", "하지만", "반면")

HEARSAY = G_MODES[1] + ("일각에서는", "일각에선", "시장에서는", "업계에서는", "평가에 힘이 실", "이란 분석이다", "라는 분석이다",
                        "이란 전망이다", "라는 전망이다", "이란 평가", "라는 평가", "는 지적도", "는 설명이다", "는 분석이다",
                        "는 전망이다", "설명도 나온다")
QUOTE_MARKS = ('"', "“", "”")
# A quotative ending followed by a reporting verb ('…다고 말했다', '…라며'); a bare '다고' is often an embedded clause
# ('있다고 판단한'), so it does not count alone.
QUOTE_RE = (r"(?:[다라]고|[다라]며|이라며|이라고|[다라]면서)\s*(?:\S+\s){0,2}?(?:말했|밝혔|설명했|전했|강조했|덧붙였|지적했|"
            r"내다봤|전망했|분석했|진단했|평가했|입을 모았|언급했|주장했|우려했|조언했|답했)|[다라]며 \"|[다라]며 “")

SOURCES = {  # category -> words, earliest in the speaker's phrase wins (not anywhere in the sentence)
    "한국은행": ("한국은행", "한은", "총재", "금통위원", "금통위", "금융통화위원회"),
    "정부": ("정부", "기획재정부", "기재부", "금융위원회", "금융당국", "금융감독원", "금감원", "장관", "대통령실", "국토교통부",
           "국토부"),
    "해외당국": ("연준", "Fed", "IMF", "OECD"),
    "전문가": ("교수", "연구위원", "연구원", "연구소", "이코노미스트", "애널리스트", "리서치", "운용역", "전문가", "랩장",
            "센터장", "고수"),
    "업계": ("시중은행", "은행권", "은행 관계자", "금융권", "업계", "건설사", "공인중개사", "협회"),
    "익명·일반화": ("일각", "시장에서는", "시장에선", "관계자"),
}
# Where an unattributed report puts its speaker ('부동산 시장에서는 …란 평가'); with no such phrase it is 익명·일반화.
HEARSAY_LOCUS = r"(?:\S+\s){0,2}\S*(?:에서는|에선)"

INDICATORS = ("원·달러 환율", "원/달러 환율", "원·달러", "원/달러", "환율", "코스피200", "코스피", "코스닥지수", "코스닥",
              "국고채 3년물", "국고채", "기준금리", "성장률", "GDP", "소비자물가", "물가", "가계대출", "주담대", "대출금리",
              "집값", "아파트값", "매매가", "전세가", "거래량", "순매수", "순매도")
# Units an indicator can carry, so a number attaches only to an indicator it can measure.
INDICATOR_UNITS = {
    "원·달러 환율": "amount", "원/달러 환율": "amount", "원·달러": "amount", "원/달러": "amount", "환율": "amount",
    "코스피200": "amount", "코스피": "points pct", "코스닥지수": "points pct", "코스닥": "points pct",
    "국고채 3년물": "pct pp", "국고채": "pct pp", "기준금리": "pct pp", "성장률": "pct pp", "GDP": "pct pp",
    "소비자물가": "pct pp", "물가": "pct pp", "가계대출": "amount", "주담대": "amount pct pp", "대출금리": "pct pp",
    "집값": "amount pct", "아파트값": "amount pct", "매매가": "amount pct", "전세가": "amount pct", "거래량": "count pct",
    "순매수": "amount", "순매도": "amount",
}
# One name per indicator in the comparison ('원·달러' and '환율' are the same number).
INDICATOR_CANON = {"원·달러 환율": "환율", "원/달러 환율": "환율", "원·달러": "환율", "원/달러": "환율", "코스닥지수": "코스닥"}
BASIS = ("전 거래일", "전일", "전장", "전월", "전년 동기", "전년", "전 분기", "종가", "장중", "오전", "오후", "연율", "누적",
         "대비", "정규장")
NUMBER_UNITS = ("%p", "%P", "%포인트", "%", "bp", "원", "달러", "조", "억", "만", "배", "포인트", "명", "건", "가구")
