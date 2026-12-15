"""Tools for the second gold set (politics, society, economy, world; up to five comparison articles).

  gold2_tools.py pool                         today's section headlines not in the first set -> gold2/new_pool.json
  gold2_tools.py source <name>                print the source article's numbered sentences
  gold2_tools.py search <name> "<query>"      NAVER news search; numbered results are saved for fetch
  gold2_tools.py fetch <name> <n> [<n> ...]   fetch search results by number; print title, outlet, size, opening
  gold2_tools.py show <name> <cid>            print a fetched candidate's numbered sentences
  gold2_tools.py select <name> <cid> ...      record up to five comparison articles, then write the gold input
"""
import html as html_lib
import json
import re
import sys
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE / "gold2"
sys.path[:0] = [str(HERE), str(HERE.parent)]  # pipeline helpers, then the repository's server package
from keys import load_keys  # noqa: E402  (NAVER keys; never printed)

load_keys()
UA ={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"}
OPINION = re.compile(r"사설|칼럼|기고|시론|논단|오피니언|\[.*?(포토|사진|영상|그래픽|속보).*?\]")
SECTIONS = {"politics": 100, "society": 102, "economy": 101, "world": 104}


def sources() -> dict:
    return json.loads((ROOT / "sources.json").read_text(encoding="utf-8"))


def source_article(name: str) -> dict:
    path = ROOT / "source" / f"{name}.json"
    return json.loads(path.read_text(encoding="utf-8"))


def pool() -> None:
    old = {r["url"] for r in json.loads((HERE / "candidates30.json").read_text(encoding="utf-8-sig"))}
    out = []
    for section, sid in SECTIONS.items():
        request = urllib.request.Request(f"https://news.naver.com/section/{sid}", headers=UA)
        page = urllib.request.urlopen(request, timeout=15).read().decode("utf-8", "replace")
        seen = []
        for m in re.finditer(r'href="(https://n\.news\.naver\.com/mnews/article/\d{3}/\d{10})[^"]*"[^>]*>\s*'
                             r'(?:<[^>]+>\s*)*([^<]{8,})<', page):
            url, title = m.group(1), html_lib.unescape(" ".join(m.group(2).split()))
            if url in old or url in [u for u, _ in seen] or OPINION.search(title):
                continue
            seen.append((url, title))
        out += [{"section": section, "url": u, "title": t} for u, t in seen[:6]]
    (ROOT / "new_pool.json").write_text(json.dumps(out, ensure_ascii=False, indent=1), encoding="utf-8")
    for i, r in enumerate(out):
        print(i, r["section"], r["title"][:60], r["url"])


def print_sentences(article: dict, tag: str) -> None:
    print(f"# {article['title']} | {article.get('publisher') or ''} | {article.get('published_at') or ''}")
    for s in article["sentences"]:
        print(f"{tag}#{s['sentence_index']}: {s['text']}")


def search(name: str, query: str) -> None:
    from server.analysis.v2.article_search import search_naver_news
    results = search_naver_news(query, display=30)
    path = ROOT / "search" / f"{name}.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    saved = json.loads(path.read_text(encoding="utf-8")) if path.exists() else []
    for item in results:
        url = item.get("link") or item.get("url") or ""
        if url and url not in [s["url"] for s in saved]:
            saved.append({"url": url, "title": item.get("title", ""), "date": item.get("search_provided_at", ""),
                          "description": item.get("description", "")})
    path.write_text(json.dumps(saved, ensure_ascii=False, indent=1), encoding="utf-8")
    for n, s in enumerate(saved):
        if any(s["url"] == (item.get("link") or item.get("url")) for item in results):
            print(f"[{n}] {s['date'][:25]} | {s['title'][:70]} | {s['url']}")


def fetch(name: str, numbers: list[str]) -> None:
    from server.analysis.v2.article_input import prepare_article
    saved = json.loads((ROOT / "search" / f"{name}.json").read_text(encoding="utf-8"))
    folder = ROOT / "cands" / name
    folder.mkdir(parents=True, exist_ok=True)
    for n in numbers:
        url = saved[int(n)]["url"]
        try:
            article = prepare_article(url)
        except Exception as exc:  # a failed page is reported, never retried silently
            print(f"[{n}] FETCH FAILED {type(exc).__name__}: {str(exc)[:120]}")
            continue
        (folder / f"c{n}.json").write_text(json.dumps(article, ensure_ascii=False), encoding="utf-8")
        opening = " ".join(s["text"] for s in article["sentences"][:2])[:160]
        print(f"[c{n}] {article.get('publisher') or '?'} | {article['title'][:60]} | {article.get('published_at') or ''} | "
              f"{len(article['sentences'])} sentences | {opening}")


def show(name: str, cid: str) -> None:
    print_sentences(json.loads((ROOT / "cands" / name / f"{cid}.json").read_text(encoding="utf-8")), cid)


def select(name: str, cids: list[str]) -> None:
    if not 1 <= len(cids) <= 5:
        raise SystemExit("select between one and five comparison articles")
    source = source_article(name)
    lines = [f"##### 원문 [S] {source['title']} | {source.get('publisher') or ''} | {source.get('published_at') or ''} | "
             f"{source.get('url') or ''}"]
    lines += [f"S#{s['sentence_index']}: {s['text']}" for s in source["sentences"]] + [""]
    for k, cid in enumerate(cids, 1):
        article = json.loads((ROOT / "cands" / name / f"{cid}.json").read_text(encoding="utf-8"))
        tag = f"A{k}"
        lines.append(f"##### 비교 {tag} [{tag}] {article['title']} | {article.get('publisher') or ''} | "
                     f"{article.get('published_at') or ''} | {article.get('url') or ''}")
        lines += [f"{tag}#{s['sentence_index']}: {s['text']}" for s in article["sentences"]] + [""]
    (ROOT / "input").mkdir(parents=True, exist_ok=True)
    (ROOT / "input" / f"{name}.txt").write_text("\n".join(lines), encoding="utf-8")
    (ROOT / "select").mkdir(parents=True, exist_ok=True)
    (ROOT / "select" / f"{name}.json").write_text(json.dumps({"name": name, "selected": cids}), encoding="utf-8")
    print(f"selected {len(cids)} for {name}; gold input written")


if __name__ == "__main__":
    command = sys.argv[1]
    if command == "pool":
        pool()
    elif command == "source":
        print_sentences(source_article(sys.argv[2]), "S")
    elif command == "search":
        search(sys.argv[2], sys.argv[3])
    elif command == "fetch":
        fetch(sys.argv[2], sys.argv[3:])
    elif command == "show":
        show(sys.argv[2], sys.argv[3])
    elif command == "select":
        select(sys.argv[2], sys.argv[3:])
