"""Conservative terminal page-chrome recognition, before source offsets exist."""
import re
from urllib.parse import urlsplit


NAVER_HOSTS = frozenset({"n.news.naver.com", "news.naver.com", "m.news.naver.com",
                         "m.entertain.naver.com", "entertain.naver.com"})
SECTION_NOTICE = ("기사의 섹션 정보는 해당 언론사의 분류를 따르고 있습니다. "
                  "언론사는 개별 기사를 2개 이상 섹션으로 중복 분류할 수 있습니다.")
COMMENT_NOTICE = ("댓글 정책 언론사별 선택제섹션별로 기사의 댓글 제공여부와 정렬방식을 언론사가 직접 결정합니다. "
                  "기사 섹션 정보가 정치/선거를 포함하는 경우 정치/선거섹션 정책이 적용됩니다. "
                  "언론사의 결정에 따라 동일한 섹션이라도 기사 단위로 댓글 제공여부와 정렬 방식이 달라질 수 있습니다. "
                  "단, 일부 댓글 운영 방식 및 운영규정에 따른 삭제나 이용제한 조치는 네이버가 직접 수행합니다.")
_COPYRIGHT = re.compile(
    r"Copyright [ⓒⒸ©] (?P<publisher>[^\n]{1,60}?)\. All rights reserved\. "
    r"(?:무단 전재 및 재배포 금지\.|무단 전재, 재배포 및 이용\(AI 학습 포함\) 금지|"
    r"무단 전재 및 재배포, AI 학습-활용 금지\.)")
_FIXED = frozenset({SECTION_NOTICE, COMMENT_NOTICE, "기사 섹션 분류 안내", "닫기",
    "개별 기사의 섹션 정보는 해당 언론사의 분류를 따르고 있습니다.",
    "이 기사를 추천합니다", "기사 추천은 24시간 내 50회까지 참여할 수 있습니다.",
    "이슈 NOW", "언론사에서 직접 선별한 이슈입니다.", "함께 볼만한 뉴스",
    "이 기사를 본 이용자들이 함께 많이 본 기사, 해당 기사와 유사한 기사, 관심 기사 등을 자동 추천합니다",
    "따뜻한 뉴스", "AI모델을 활용해 선정한, 세상의 따뜻한 소식을 전하는 뉴스입니다."})
_SECTION = re.compile(r"이 기사는 언론사에서 (?:정치|경제|사회|생활/문화|IT/과학|세계|스포츠|연예) 섹션으로 분류했습니다\.")
# Exact, audited terminal notices only. Do not generalize to arbitrary text
# after a copyright keyword or to related-story headlines inside a paragraph.
_SITE_SUFFIXES = {
    "sateconomy.co.kr": "[저작권자ⓒ 토요경제. 무단전재-재배포 금지]",
    "idsn.co.kr": "[저작권자ⓒ 매일안전신문. 무단전재-재배포 금지]",
    "www.newsfc.co.kr": "저작권자 © 금융소비자뉴스 무단전재 및 재배포 금지",
    "news.einfomax.co.kr": "<저작권자 (c) 연합인포맥스, 무단전재 및 재배포 금지, AI 학습 및 활용 금지>",
    "www.ajunews.com": "©'5개국어 글로벌 경제신문' 아주경제. 무단전재·재배포 금지",
    "www.newstomato.com": "ⓒ 맛있는 뉴스토마토, 무단 전재 - 재배포 금지\n관련기사",
    "www.tjb.co.kr": "Copyright Ⓒ TJB. All rights reserved. 무단 전재, 재배포 및 AI학습 이용 금지\n출처 : TJB 뉴스\n*",
    "www.ibabynews.com": "Copyright ⓒ 베이비뉴스 · [email protected]저작권자 © 베이비뉴스 무단 전재 및 재배포 금지베이비뉴스 기사후원 ARS 1533-5155후원 안내",
}
_KNNEWS_SUFFIX = re.compile(
    r"< 경남신문의 콘텐츠는 저작권법의 보호를 받는 바, 무단전재·크롤링·복사·재배포를 금합니다\. >"
    r"[ \t]*\r?\n[ \t]*- [가-힣]{2,10} 기자의 다른기사 검색"
    r"[ \t]*\r?\n[ \t]*- 경남신문 > (?:정치|경제|사회|문화|스포츠)"
    r"[ \t]*\r?\n[^\r\n]{1,300}\r?\n[^\r\n]{1,300}"
    r"\r?\n[ \t]*- 기사입력 :(?: 최종수정 :)?\s*\Z")

_THEFACT_HOSTS = frozenset({"news.tf.co.kr", "www.tf.co.kr"})
_THEFACT_AUTHOR_EMAIL = re.compile(r"[\w.+-]+@tf\.co\.kr", re.IGNORECASE)
_THEFACT_TIPS = frozenset({
    "발로 뛰는 <더팩트>는 24시간 여러분의 제보를 기다립니다.",
    "발로 뛰는 더팩트는 24시간 여러분의 제보를 기다립니다.",
})
_THEFACT_NAVER_PATH = re.compile(r"/(?:mnews/)?article/629/[0-9]+/?")
_THEFACT_TIP_EMAIL = "이메일: jebo@tf.co.kr"


def _thefact_tip_detail(detail: str) -> bool:
    """Recognize the site's fixed tip links, not arbitrary article sentences."""
    return (detail.startswith("카카오톡: '더팩트제보'")
            or detail.casefold() == _THEFACT_TIP_EMAIL
            or detail.startswith(("뉴스 홈페이지: https://talk.tf.co.kr/",
                                  "뉴스 홈페이지: http://talk.tf.co.kr/"))
            or detail.startswith("네이버 메인 더팩트 구독하고")
            or detail.startswith("그곳이 알고싶냐?"))


def _strip_thefact_footer(body: str) -> str:
    """Remove only a verified terminal tip block and its adjacent author email.

    Trafilatura includes The Fact's ``dl.botJebo`` in otherwise good article
    extraction. Require its exact heading and tip email within a short final
    run. A standalone reporter email, a quoted heading, or an unexpected line
    after the heading is left intact rather than risking lost story text.
    """
    lines = body.splitlines(keepends=True)
    nonblank = [(index, line.strip()) for index, line in enumerate(lines) if line.strip()]
    for position in range(max(0, len(nonblank) - 12), len(nonblank)):
        index, line = nonblank[position]
        if line.lstrip("- ").strip() not in _THEFACT_TIPS:
            continue
        details = [text.lstrip("-·▶ ").strip() for _, text in nonblank[position + 1:]]
        if (not details
                or not all(_thefact_tip_detail(text) for text in details)
                or _THEFACT_TIP_EMAIL not in {detail.casefold() for detail in details}):
            continue
        if position and _THEFACT_AUTHOR_EMAIL.fullmatch(nonblank[position - 1][1]):
            index = nonblank[position - 1][0]
        prefix = "".join(lines[:index]).rstrip()
        return prefix if prefix else body
    return body


def clean_article_footer(body: str, url: str) -> str:
    """Return an exact prefix or the unchanged source; never remove unknown tails."""
    try:
        parsed = urlsplit(url)
        if parsed.scheme not in {"http", "https"}:
            return body
    except ValueError:
        return body
    if (parsed.hostname in _THEFACT_HOSTS
            or (parsed.hostname in NAVER_HOSTS and _THEFACT_NAVER_PATH.fullmatch(parsed.path))):
        body = _strip_thefact_footer(body)
    if parsed.hostname == "www.knnews.co.kr":
        match = _KNNEWS_SUFFIX.search(body)
        if match:
            prefix = body[:match.start()].rstrip()
            return prefix if prefix else body
    lines = body.splitlines(keepends=True)
    offsets, cursor = [], 0
    for line in lines:
        offsets.append(cursor)
        cursor += len(line)
    normalized = [" ".join(line.split()) for line in lines]
    if parsed.hostname in _SITE_SUFFIXES:
        expected = _SITE_SUFFIXES[parsed.hostname].splitlines()
        visible = [(index, line) for index, line in enumerate(normalized) if line]
        if len(visible) >= len(expected) and [line for _, line in visible[-len(expected):]] == expected:
            index = visible[-len(expected)][0]
            if parsed.hostname == "www.ibabynews.com" and index and normalized[index - 1] == "이 기사 어떠셨나요?":
                index -= 1
            prefix = body[:offsets[index]].rstrip()
            return prefix if prefix else body
    if parsed.hostname not in NAVER_HOSTS:
        return body
    for index, line in enumerate(normalized):
        copyright_match = _COPYRIGHT.fullmatch(line)
        if not copyright_match and line not in {SECTION_NOTICE, COMMENT_NOTICE}:
            continue
        publisher = copyright_match["publisher"] if copyright_match else None
        allowed = set(_FIXED)
        if publisher:
            allowed.update({f"{publisher} 주요뉴스해당 언론사에서 선정하며 언론사(아웃링크)로 이동합니다.",
                            f"{publisher} 많이 본 뉴스"})
            if publisher == "블로터":
                allowed.update({"-", "QR을 촬영해보세요. Corporate Action 뉴스 서비스 : 넘버스"})
        if any(tail and tail not in allowed and not _SECTION.fullmatch(tail)
               for tail in normalized[index + 1:]):
            # Do not try a later boundary and remove only part of an uncertain block.
            return body
        prefix = body[:offsets[index]].rstrip()
        return prefix if prefix else body
    return body
