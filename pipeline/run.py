"""One batch of events from the day's news to the database, step by step, as the team runs it.

  python pipeline/run.py auto <YYYYMMDD> [--yes]       every step below from the date alone, the person's picks done
                                                       by the model (batch ps_matrix<YYYYMMDD>); with --yes and
                                                       DATABASE_URL, then `upload`
  python pipeline/run.py upload <batch> --yes          DATABASE_URL: import, patch, pairs, drop-pairs, wording, write

  python pipeline/run.py days <YYYYMMDD>               the day's politics / society stories run by several outlets
  python pipeline/run.py pick <YYYYMMDD> <batch> S0.m2=p101 S4.m0=s102 ...
                                                       chosen stories (and the member article used as the source)
                                                       -> <batch>/runs.txt
  python pipeline/run.py analyze <batch> [<runs.txt>]  per event: comparison articles, issues, A-G highlights
  python pipeline/run.py expand <batch>                every comparison per highlight a reader can feel; which of
                                                       them state the same fact; the tone of every wording
  python pipeline/run.py dataset <batch>               the batch in the import format, checked on a local SQLite
  python pipeline/run.py cards <batch>                 the view card of every article
  python pipeline/run.py qc <batch> [--apply]          a second model reads every comparison and card
  python pipeline/run.py drop <batch> <event>          moves a failed event to econ_events/_failed (then dataset again)
  python pipeline/run.py import <batch> --yes          DATABASE_URL: backup, align, dry run, import
  python pipeline/run.py patch <batch> --yes           DATABASE_URL: highlights with their comparisons both ways,
                                                       same-fact links, tones, then view cards
  python pipeline/run.py pairs <batch>|all             DATABASE_URL (read) + model: is every stored comparison about the
                                                       same content? -> pair_review.json for a person to mark
  python pipeline/run.py drop-pairs <batch>|all --yes  DATABASE_URL: deletes the marked comparisons
  python pipeline/run.py wording <batch>|all           DATABASE_URL (read) + model: tones as a reader feels them, then
                                                       each highlight's 기준 and message groups -> tone_review.json, ...
  python pipeline/run.py write <batch>|all --yes       DATABASE_URL: tones and wording groups, then a served check

<batch> is a folder name under pipeline/econ_events starting with ps_matrix (ps_matrix10, ...). The model is
FRAMELESS_PIPELINE_MODEL (default claude-opus-5-5 through the Claude Code CLI). See pipeline/README.md.
"""
import hashlib
import json
import os
import shutil
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parent
STEPS = HERE / "steps"
WORK = HERE / "econ_events"
DB = WORK / "event_issue_db"
PY = sys.executable
MODEL = os.environ.get("FRAMELESS_PIPELINE_MODEL", "claude-opus-5-5")


def run(args: list, cwd: Path = STEPS, env: dict | None = None) -> None:
    print("$ " + " ".join(str(a) for a in args), flush=True)
    code = subprocess.run([PY, *map(str, args)], cwd=cwd, env={**os.environ, **(env or {})}).returncode
    if code:
        sys.exit(f"step failed ({code})")


def batch_dir(name: str) -> Path:
    if not name.startswith("ps_matrix"):
        sys.exit("batch names start with ps_matrix (the card and patch steps find batches by that prefix)")
    return WORK / name


def events(batch: Path) -> list[Path]:
    return sorted(f for f in batch.iterdir() if f.is_dir() and (f / "matrix.json").exists())


def categories(batch: Path) -> dict:
    """slug -> category from runs.txt (<slug>=<url>|<CATEGORY>)."""
    out = {}
    for line in (batch / "runs.txt").read_text(encoding="utf-8").splitlines():
        if line.strip():
            spec, category = line.strip().rsplit("|", 1)
            out[spec.split("=", 1)[0]] = category
    return out


def need_db(argv: list) -> None:
    if "--yes" not in argv:
        sys.exit("this step writes to the database in DATABASE_URL: add --yes")
    if not os.environ.get("DATABASE_URL"):
        sys.exit("set DATABASE_URL in the environment (never in a file)")
    os.environ.pop("FRAMELESS_USE_SQLITE", None)


def link_dir(link: Path, target: Path) -> None:
    if link.exists():
        return
    try:
        link.symlink_to(target, target_is_directory=True)
    except OSError:  # Windows without the symlink right: a junction
        subprocess.run(["cmd", "/c", "mklink", "/J", str(link), str(target)], check=True, capture_output=True)


def days(date: str) -> None:
    run(["gold3_days.py", "list", date], cwd=HERE)
    run(["gold3_days.py", "brief", date], cwd=HERE)


def pick(date: str, name: str, choices: list) -> None:
    """S<k>.m<n>=<slug> from the `days` listing -> a line <slug>=<url>|<CATEGORY> in <batch>/runs.txt."""
    day = json.loads((HERE / "gold2" / "days" / f"{date}.json").read_text(encoding="utf-8"))
    batch = batch_dir(name)
    batch.mkdir(parents=True, exist_ok=True)
    lines = []
    for choice in choices:
        where, slug = choice.split("=", 1)
        story, member = where.split(".")
        s = day["stories"][int(story.lstrip("Ss"))]
        m = s["members"][int(member.lstrip("m"))]
        lines.append(f"{slug}={m['url']}|{'POLITICS' if s['section'] == 'politics' else 'SOCIETY'}")
        print(f"{lines[-1]}   {m['title']}")
    with open(batch / "runs.txt", "a", encoding="utf-8") as out:
        out.write("".join(line + "\n" for line in lines))


def analyze(name: str, runs: str | None) -> None:
    batch = batch_dir(name)
    batch.mkdir(parents=True, exist_ok=True)
    if runs:
        (batch / "runs.txt").write_text(Path(runs).read_text(encoding="utf-8-sig"), encoding="utf-8")
    for slug in categories(batch):
        (batch / slug).mkdir(exist_ok=True)
    run(["run_events.py", batch, batch / "runs.txt", "5"])


def expand(name: str) -> None:
    run(["expand_compare2.py", MODEL, *events(batch_dir(name))])


def dataset(name: str) -> None:
    batch = batch_dir(name)
    cats = categories(batch)
    rows = []
    for folder in events(batch):
        url = json.loads((folder / "matrix.json").read_text(encoding="utf-8"))["articles"][0]["url"]
        rows.append([str(folder), cats[folder.name], "pairs-" + hashlib.sha256(url.encode()).hexdigest()[:16]])
    (batch / "events.json").write_text(json.dumps(rows, ensure_ascii=False, indent=1), encoding="utf-8")
    run(["event_db_dataset.py", REPO, WORK / f"event_issue_dataset_{name}.json", batch / "events.json"],
        env={"FRAMELESS_USE_SQLITE": "1"})


def cards(name: str) -> None:
    """In a staging root that holds only this batch, so the batched card calls never relabel earlier events."""
    batch = batch_dir(name)
    stage = WORK / "_cards" / name
    (stage / "event_issue_db").mkdir(parents=True, exist_ok=True)
    link_dir(stage / name, batch)
    data = json.loads((WORK / f"event_issue_dataset_{name}.json").read_text(encoding="utf-8"))
    rows = json.loads((batch / "events.json").read_text(encoding="utf-8"))
    names = {p["code"]: p["name_ko"] for p in data["publishers"]}
    stats = []
    for (folder, category, _), cluster in zip(rows, data["clusters"]):
        m = json.loads((Path(folder) / "matrix.json").read_text(encoding="utf-8"))
        feed = [a for a in cluster["articles"] if a.get("is_feed_visible", True)]
        stats.append({"category": category, "event": m["event"],
                      "publisher": names.get(feed[0]["publisher"], feed[0]["publisher"])})
    (stage / "feed_stats.json").write_text(json.dumps(stats, ensure_ascii=False, indent=1), encoding="utf-8")
    env = {"CARD_CATEGORIES": ",".join(sorted({r[1] for r in rows}))}
    run(["angle_view.py", MODEL, stage / "feed_stats.json", stage], env=env)
    for step in ("angle_kind.py", "angle_tone.py", "angle_stance.py", "angle_owner.py", "angle_fix_feed.py",
                 "angle_owner.py"):
        run([step, MODEL, stage], env=env)
    run(["view_groups.py", stage], env=env)
    run(["view_card_all.py", stage], env=env)


def qc(name: str, apply: bool) -> None:
    run(["qc_check.py", MODEL, *events(batch_dir(name)), *(["--apply"] if apply else [])])


def drop(name: str, slug: str) -> None:
    (WORK / "_failed").mkdir(exist_ok=True)
    shutil.move(str(batch_dir(name) / slug), str(WORK / "_failed" / f"{slug}_{name}"))
    print(f"moved {slug}; run `dataset {name}` again")


def import_batch(name: str) -> None:
    DB.mkdir(parents=True, exist_ok=True)
    raw, aligned = WORK / f"event_issue_dataset_{name}.json", WORK / f"event_issue_dataset_{name}_aligned.json"
    run(["db_news_v6.py", "backup", raw, DB / f"backup_before_{name}.json"], env={"FRAMELESS_SERVER_DIR": str(REPO)})
    run(["db_news_v6.py", "align", raw, aligned], env={"FRAMELESS_SERVER_DIR": str(REPO)})
    run(["db_news_v6.py", "import", aligned, "--dry-run"], env={"FRAMELESS_SERVER_DIR": str(REPO)})
    run(["db_news_v6.py", "import", aligned], env={"FRAMELESS_SERVER_DIR": str(REPO)})


def patch(name: str) -> None:
    env = {"EXPAND_BATCH": name}
    run([STEPS / "expand_db_patch.py", "apply", DB / f"backup_before_expand_{name}.json", "--yes"], cwd=REPO, env=env)
    run([STEPS / "view_card_db_patch.py", "apply", DB / f"backup_before_view_card_{name}.json", "--yes"], cwd=REPO,
        env=env)


def reader_work(name: str) -> Path:
    """The work folder of the reader steps: <batch>/_reader, or econ_events/_reader_all for the whole database."""
    return WORK / "_reader_all" if name == "all" else batch_dir(name) / "_reader"


def reader(step: str, name: str) -> None:
    work = reader_work(name)
    if step == "pairs":
        run(["reader_polish.py", "items", work, name])
        run(["reader_polish.py", "pairs", MODEL, work])
        run(["reader_polish.py", "pair-review", MODEL, work])
    elif step == "wording":  # rows read again, so comparisons dropped since `pairs` are left out
        run(["reader_polish.py", "items", work, name])
        for sub in ("tones", "tone-review", "versions", "messages"):
            run(["reader_polish.py", sub, MODEL, work])
    else:  # drop-pairs, write
        run(["reader_polish.py", step, work, "--yes"])


def drop_failed(name: str) -> int:
    """Leaves out the events auto_pick.py failed lists; returns how many."""
    out = subprocess.run([PY, "auto_pick.py", "failed", name], cwd=STEPS, capture_output=True, text=True,
                         encoding="utf-8").stdout.split()
    for slug in out:
        drop(name, slug)
    return len(out)


def auto(date: str) -> str:
    """Every step from the date to the files `upload` stores, with the picks a person made done by the model."""
    name = f"ps_matrix{date}"
    days(date)
    if os.environ.get("DATABASE_URL"):  # stories already in the database are not picked again
        run(["auto_pick.py", "known", date])
    run(["auto_pick.py", "pick", MODEL, date, name])
    analyze(name, None)
    drop_failed(name)
    if not events(batch_dir(name)):
        sys.exit("no event finished the analysis")
    expand(name)
    dataset(name)
    cards(name)
    qc(name, False)
    if drop_failed(name):
        if not events(batch_dir(name)):
            sys.exit("no event passed the check")
        dataset(name)
    qc(name, True)
    print(f"\ndone: {batch_dir(name)} (import file {WORK / f'event_issue_dataset_{name}.json'})")
    return name


def upload(name: str) -> None:
    """import, patch, then the reader steps with the model's review in place of a person's."""
    import_batch(name)
    patch(name)
    for step in ("pairs", "drop-pairs", "wording", "write"):
        reader(step, name)


def main(argv: list) -> None:
    if len(argv) < 2:
        sys.exit(__doc__)
    command, args = argv[1], argv[2:]
    if command == "days":
        days(args[0])
    elif command == "pick":
        pick(args[0], args[1], args[2:])
    elif command == "analyze":
        analyze(args[0], args[1] if len(args) > 1 else None)
    elif command == "expand":
        expand(args[0])
    elif command == "dataset":
        dataset(args[0])
    elif command == "cards":
        cards(args[0])
    elif command == "qc":
        qc(args[0], "--apply" in args)
    elif command == "drop":
        drop(args[0], args[1])
    elif command == "import":
        need_db(args)
        import_batch(args[0])
    elif command == "patch":
        need_db(args)
        patch(args[0])
    elif command in ("pairs", "wording"):
        if not os.environ.get("DATABASE_URL"):
            sys.exit("set DATABASE_URL in the environment (never in a file)")
        os.environ.pop("FRAMELESS_USE_SQLITE", None)
        reader(command, args[0])
    elif command in ("drop-pairs", "write"):
        need_db(args)
        reader(command, args[0])
    elif command == "auto":
        if "--yes" in args:
            need_db(args)  # checked before the long run, not after it
        name = auto(args[0])
        if "--yes" in args:
            upload(name)
        else:
            print(f"to store it: python pipeline/run.py upload {name} --yes  (DATABASE_URL set)")
    elif command == "upload":
        need_db(args)
        upload(args[0])
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(sys.argv)
