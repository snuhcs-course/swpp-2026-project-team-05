"""Politics and society stories of past days for new events (gold2 layout, names n<MMDD><a-e>).

  gold3_days.py list <YYYYMMDD> ...     the day's sub-section listings (politics 264-269, society 250-257 without
                                        incidents), titles grouped into stories by shared title words, kept when six or
                                        more outlets ran one -> gold2/days/<date>.json
  gold3_days.py brief <YYYYMMDD>        the day's stories as text for the picker

A story is a connected group of titles that share at least two title words and a fifth of their letter pairs; its
outlets are the distinct press codes of its links (a source and five comparisons need six).
"""
import html as html_lib
import json
import re
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
sys.stdout.reconfigure(encoding="utf-8")
from gold2_tools import OPINION, UA  # noqa: E402  (loads the NAVER keys; never printed)

ROOT = HERE / "gold2"
DAYS = ROOT / "days"
SUBS = [("politics", s) for s in ("264", "265", "266", "267", "268", "269")]
SUBS += [("society", s) for s in ("250", "251", "252", "254", "59b", "255", "256", "257")]
ITEM = re.compile(r'<a href="(https://n\.news\.naver\.com/mnews/article/(\d{3})/(\d{10}))[^"]*"[^>]*class="sa_text_title[^"]*"[^>]*>'
                  r'\s*<strong class="sa_text_strong">([^<]+)</strong>')
SOFT = re.compile(r"\[(포토|사진|영상|그래픽|카드뉴스|인터뷰|부고|인사|동정|오늘의|날씨|칼럼|사설|기고|시론|만평)|포토\]|부고|인사\]|"
                  r"^\[?속보\]?|브리핑|일정|간추린|헤드라인|주요뉴스")
STOP = {"단독", "종합", "속보", "포토", "영상", "오늘", "뉴스", "기자", "이런정치", "있다", "없다", "한다", "했다", "위해", "대해"}
# The listing shows the first 36 articles of each sub-section only; a story with three outlets there is usually run by
# many more, and the Naver search API fills its comparisons.
MIN_OUTLETS = 3


def words(title: str) -> set:
    return {w for w in re.findall(r"[가-힣A-Za-z0-9]{2,}", title) if w not in STOP}


def grams(t: str) -> set:
    t = re.sub(r"[^\w]", "", t)
    return {t[i:i + 2] for i in range(len(t) - 1)}


def fetch(date: str, section: str, sub: str) -> list[dict]:
    url = f"https://news.naver.com/breakingnews/section/{'100' if section == 'politics' else '102'}/{sub}?date={date}"
    try:
        page = urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=20).read().decode("utf-8", "replace")
    except Exception as exc:  # a page that fails is reported and skipped
        print("failed", url, type(exc).__name__, flush=True)
        return []
    out = []
    for m in ITEM.finditer(page):
        title = html_lib.unescape(" ".join(m.group(4).split()))
        if OPINION.search(title) or SOFT.search(title) or len(title) < 12:
            continue
        out.append({"url": m.group(1), "press": m.group(2), "title": title, "section": section, "sub": sub})
    return out


def stories(items: list[dict]) -> list[dict]:
    seen, unique = set(), []
    for it in items:
        if it["url"] not in seen:
            seen.add(it["url"])
            unique.append(it)
    w = [words(it["title"]) for it in unique]
    g = [grams(it["title"]) for it in unique]
    parent = list(range(len(unique)))

    def find(i):
        while parent[i] != i:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i
    for i in range(len(unique)):
        for j in range(i + 1, len(unique)):
            if len(w[i] & w[j]) >= 2 and len(g[i] & g[j]) / max(1, len(g[i] | g[j])) >= 0.2:
                parent[find(i)] = find(j)
    groups = {}
    for i in range(len(unique)):
        groups.setdefault(find(i), []).append(unique[i])
    out = []
    for members in groups.values():
        outlets = {m["press"] for m in members}
        if len(outlets) < MIN_OUTLETS:
            continue
        sections = [m["section"] for m in members]
        out.append({"outlets": len(outlets), "section": max(set(sections), key=sections.count), "members": members})
    out.sort(key=lambda s: -s["outlets"])
    return out


def list_day(date: str) -> None:
    with ThreadPoolExecutor(6) as pool:
        parts = list(pool.map(lambda s: fetch(date, *s), SUBS))
    items = [it for part in parts for it in part]
    found = stories(items)
    DAYS.mkdir(parents=True, exist_ok=True)
    (DAYS / f"{date}.json").write_text(json.dumps({"date": date, "articles": len(items), "stories": found, "items": items},
                                                  ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"{date}: articles {len(items)}, stories with {MIN_OUTLETS} outlets or more {len(found)} "
          f"{[(s['section'][:3], s['outlets']) for s in found[:12]]}", flush=True)


def brief(date: str) -> str:
    day = json.loads((DAYS / f"{date}.json").read_text(encoding="utf-8"))
    lines = [f"# {date[:4]}-{date[4:6]}-{date[6:]} 정치·사회 기사 묶음 ({len(day['stories'])}개)"]
    for k, s in enumerate(day["stories"][:30]):
        lines.append(f"\n## S{k} ({s['section']}, 언론사 {s['outlets']}곳, 기사 {len(s['members'])}개)")
        lines += [f"- m{n} [{m['press']}] {m['title']}" for n, m in enumerate(s["members"][:40])]
    return "\n".join(lines)


if __name__ == "__main__":
    if sys.argv[1] == "list":
        for d in sys.argv[2:]:
            list_day(d)
    elif sys.argv[1] == "brief":
        print(brief(sys.argv[2]))
