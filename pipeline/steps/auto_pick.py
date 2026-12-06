"""The picks a person made by hand, done by the model and code with the same rules (pipeline/README.md §1, §3).

  auto_pick.py known <YYYYMMDD>                 DATABASE_URL (read): which of the day's article links are already
                                                stored -> gold2/days/<date>_known.json (those stories are skipped)
  auto_pick.py pick <model> <YYYYMMDD> <batch> [<count>]
                                                the model picks up to <count> (default 12: ten and two spares)
                                                stories from the day's listing, each with a source article; code keeps
                                                a source only when it is a straight article of eight or more sentences
                                                -> econ_events/<batch>/runs.txt
  auto_pick.py failed <batch>                   events to leave out: analysis that did not finish, no comparison left
                                                after qc, or a failed card sentence; one folder name per line
"""
import json
import os
import re
import sys
from pathlib import Path

PIPELINE = Path(__file__).resolve().parent.parent
REPO = PIPELINE.parent
DAYS = PIPELINE / "gold2" / "days"
WORK = PIPELINE / "econ_events"
sys.path[:0] = [str(PIPELINE), str(REPO)]
sys.stdout.reconfigure(encoding="utf-8")
BRIEF = """# 할 일
뉴스 앱은 한 사건을 여러 언론사가 어떻게 다르게 썼는지 보여 줍니다. 아래는 그날 여러 언론사가 쓴 사건 목록입니다.
분석할 사건을 최대 {count}개 고르고, 사건마다 기준 기사(m 번호)를 후보 순서대로 세 개까지 고르세요.

사건 고르는 기준(팀이 지켜 온 것):
- 입장이 갈리는 사건(발언 공방, 판결, 단속, 정책 논쟁)을 고릅니다. 통계 발표·설문·행사 안내·사고 속보는 표현 차이가 약해 고르지 않습니다.
- 언론사 수가 많은 사건을 우선합니다(비교 기사가 다섯 곳 이상 필요합니다).
- 같은 사건을 두 번 고르지 않습니다.

기준 기사: 사설·칼럼·포토·속보·인터뷰가 아닌 스트레이트 기사로, 제목이 사건을 그대로 전하는 것을 고릅니다.
`slug_kind`는 정치 사건이면 `p`, 사회 사건이면 `s`입니다."""
SCHEMA = {"type": "object", "additionalProperties": False, "required": ["stories"], "properties": {"stories": {
    "type": "array", "items": {"type": "object", "additionalProperties": False,
                               "required": ["story", "members", "slug_kind", "why"],
                               "properties": {"story": {"type": "integer"},
                                              "members": {"type": "array", "items": {"type": "integer"}},
                                              "slug_kind": {"type": "string", "enum": ["p", "s"]},
                                              "why": {"type": "string"}}}}}}


def norm(url: str) -> str:
    return url.split("?")[0].rstrip("/")


def known(date: str) -> None:
    os.environ.pop("FRAMELESS_USE_SQLITE", None)
    os.environ.setdefault("DJANGO_SETTINGS_MODULE", "server.settings")
    import django
    django.setup()
    from server.models import Article
    day = json.loads((DAYS / f"{date}.json").read_text(encoding="utf-8"))
    urls = {norm(m["url"]) for s in day["stories"] for m in s["members"]}
    stored = {norm(u) for u in Article.objects.filter(canonical_url__startswith="https://n.news.naver.com/")
              .values_list("canonical_url", flat=True)}
    hit = sorted(urls & stored)
    (DAYS / f"{date}_known.json").write_text(json.dumps(hit, ensure_ascii=False), encoding="utf-8")
    print("links of the day already stored", len(hit))


def sentences(url: str) -> int:
    from server.analysis.v2.article_input import prepare_article
    try:
        return len([s for s in prepare_article(url).get("sentences") or [] if s["text"].strip()])
    except Exception as e:  # noqa: BLE001
        print("  could not read", url, type(e).__name__)
        return 0


def pick(model: str, date: str, batch: str, count: int) -> None:
    os.environ.pop("DATABASE_URL", None)
    os.environ["FRAMELESS_USE_SQLITE"] = "1"
    os.environ.setdefault("DJANGO_SETTINGS_MODULE", "server.settings")
    import django
    django.setup()
    import llm_client as L
    day = json.loads((DAYS / f"{date}.json").read_text(encoding="utf-8"))
    seen_path = DAYS / f"{date}_known.json"
    seen = set(json.loads(seen_path.read_text(encoding="utf-8"))) if seen_path.exists() else set()
    for f in WORK.glob("ps_matrix*/runs.txt"):  # events of earlier local batches
        seen |= {norm(line.split("=", 1)[1].rsplit("|", 1)[0]) for line in f.read_text(encoding="utf-8").splitlines()
                 if "=" in line}
    lines, shown = [], []
    for k, s in enumerate(day["stories"][:30]):
        if any(norm(m["url"]) in seen for m in s["members"]):
            continue
        shown.append(k)
        lines.append(f"\n## S{k} ({s['section']}, 언론사 {s['outlets']}곳, 기사 {len(s['members'])}개)")
        lines += [f"- m{n} [{m['press']}] {m['title']}" for n, m in enumerate(s["members"][:40])]
    if not shown:
        sys.exit("no new story on this day")
    out = WORK / batch
    out.mkdir(parents=True, exist_ok=True)
    ans = L.ask(out / "llm", "auto_pick", BRIEF.format(count=count) + "\n\n# 사건 목록\n" + "\n".join(lines), SCHEMA,
                model, "medium")
    mmdd, picked = date[4:], []
    for s in ans["stories"][:count]:
        if s["story"] not in shown:
            continue
        story = day["stories"][s["story"]]
        member = next((story["members"][n] for n in s["members"] if 0 <= n < len(story["members"])
                       and sentences(story["members"][n]["url"]) >= 8), None)
        if member is None:
            print(f"  S{s['story']}: no source article of eight sentences or more, skipped")
            continue
        slug = f"{s['slug_kind']}{mmdd}{chr(ord('a') + len(picked))}"
        category = "POLITICS" if story["section"] == "politics" else "SOCIETY"
        picked.append(f"{slug}={member['url']}|{category}")
        print(f"{picked[-1]}   {member['title']}   ({s['why']})")
    if not picked:
        sys.exit("no story kept")
    (out / "runs.txt").write_text("".join(p + "\n" for p in picked), encoding="utf-8")


def failed(batch: str) -> None:
    for folder in sorted(p for p in (WORK / batch).iterdir() if p.is_dir() and not p.name.startswith(("_", "llm"))):
        if not all((folder / n).exists() for n in ("matrix.json", "issue_positions.json", "direct_ag.json")):
            print(folder.name)
            continue
        qc = folder / "qc.json"
        if qc.exists():
            r = json.loads(qc.read_text(encoding="utf-8"))
            if not any(c.get("verdict") == "pass" for c in r.get("comparisons", [])) or \
                    (r.get("card") is not None and not r["card"].get("sentence_ok", True)):
                print(folder.name)


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else ""
    if cmd == "known":
        known(sys.argv[2])
    elif cmd == "pick":
        pick(sys.argv[2], sys.argv[3], sys.argv[4], int(sys.argv[5]) if len(sys.argv) > 5 else 12)
    elif cmd == "failed":
        failed(sys.argv[2])
    else:
        sys.exit(__doc__)
