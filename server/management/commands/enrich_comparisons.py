"""Post-import stages on stored analysis: S7 sibling comparisons and S8 wording tone (server/comparison_enrichment.py).

  siblings <plan.json> [--verdicts v.jsonl]   read-only: pairs → judge (model, or reviewed verdicts) → plan file
  apply-siblings <plan.json> --journal <j>    inserts the plan's rows; the journal lists their ids
  rollback-siblings <j>                       deletes exactly the rows the journal lists
  tone <labels.json> [--all] [--labels l.jsonl] read-only: highlights → tone (model, or reviewed labels) → labels file
  apply-tone <labels.json> --backup <b>       stores the tones; the backup holds each article's previous value
  restore-tone <b>                            puts every touched article's previous value back

Model calls use the staged analysis's client (OPENROUTER_API_KEY, FRAMELESS_STAGED_MODEL). Output files are new
files only and hold sentences, not article bodies. Writes need --yes.
"""

import json
import os
from collections import Counter
from pathlib import Path

from django.core.management.base import BaseCommand, CommandError

from server import comparison_enrichment as E
from server.analysis.staged import enrich, llm

ACTIONS = ("siblings", "apply-siblings", "rollback-siblings", "tone", "apply-tone", "restore-tone")


def _new_file(path: Path, value) -> None:
    fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "w", encoding="utf-8") as handle:
        json.dump(value, handle, ensure_ascii=False, indent=1)


def _read(path: Path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def _jsonl(path: Path) -> list[dict]:
    return [json.loads(line) for line in path.read_text(encoding="utf-8-sig").splitlines() if line.strip()]


def _ask():
    if not llm.configured():
        raise CommandError("OPENROUTER_API_KEY is not set; pass reviewed verdicts / labels instead")
    return llm.ask


class Command(BaseCommand):
    help = "S7 sibling comparisons and S8 wording tone on stored analysis (plans are read-only; writes need --yes)."

    def add_arguments(self, parser):
        parser.add_argument("action", choices=ACTIONS)
        parser.add_argument("path", type=Path)
        parser.add_argument("--verdicts", type=Path, help="reviewed S7 verdicts JSONL instead of the model")
        parser.add_argument("--labels", type=Path, help="reviewed S8 labels JSONL ({id, tone}) instead of the model")
        parser.add_argument("--all", action="store_true", help="S8: relabel highlights that already have a tone")
        parser.add_argument("--journal", type=Path)
        parser.add_argument("--backup", type=Path)
        parser.add_argument("--yes", action="store_true")

    def handle(self, *args, action, path, **o):
        if action in ("apply-siblings", "rollback-siblings", "apply-tone", "restore-tone") and not o["yes"]:
            raise CommandError(f"{action} writes to the database; add --yes")
        try:
            getattr(self, action.replace("-", "_"))(path, o)
        except (OSError, ValueError, KeyError) as exc:
            raise CommandError(str(exc)) from exc

    def siblings(self, path, o):
        pairs = E.sibling_pairs()
        if o["verdicts"]:
            verdicts = {v["id"]: v for v in _jsonl(o["verdicts"])}
        else:
            verdicts = enrich.judge_siblings(pairs, _ask())
        plan = E.sibling_plan(pairs, verdicts)
        plan["verdicts"] = {pid: verdicts[pid] for pid in sorted(verdicts) if pid in {p["id"] for p in pairs}}
        _new_file(path, plan)
        shown = Counter(v.get("code") for v in plan["verdicts"].values() if v.get("verdict") == "show")
        self.stdout.write(f"pairs {len(pairs)} | shown {sum(shown.values())} {dict(sorted(shown.items()))} | "
                          f"rows {len(plan['rows'])} on {len({r['finding'] for r in plan['rows']})} highlights | "
                          f"skipped {plan['skipped']}")

    def apply_siblings(self, path, o):
        if not o["journal"]:
            raise CommandError("apply-siblings needs --journal <new file>")
        rows = _read(path)["rows"]
        _new_file(o["journal"], {"ids": [r["id"] for r in rows]})
        self.stdout.write(f"inserted {E.apply_sibling_rows(rows)}")

    def rollback_siblings(self, path, o):
        self.stdout.write(f"deleted {E.rollback_sibling_rows(_read(path)['ids'])}")

    def tone(self, path, o):
        items = E.tone_items(only_missing=not o["all"])
        if o["labels"]:
            wanted = {i["id"] for i in items}
            labels = {x["id"]: x["tone"] for x in _jsonl(o["labels"]) if x["id"] in wanted and x.get("tone") in enrich.TONES}
        else:
            labels = enrich.label_tones(items, _ask())
        _new_file(path, {"labels": labels})
        self.stdout.write(f"highlights {len(items)} | labelled {len(labels)} {dict(Counter(labels.values()))}")

    def apply_tone(self, path, o):
        if not o["backup"]:
            raise CommandError("apply-tone needs --backup <new file>")
        labels = _read(path)["labels"]
        fd = os.open(o["backup"], os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)  # refuse before writing anything
        with os.fdopen(fd, "w", encoding="utf-8") as handle:
            previous, written = E.apply_tones(labels)
            json.dump(previous, handle, ensure_ascii=False)
        self.stdout.write(f"articles {len(previous)} | tones {written} | skipped {len(labels) - written}")

    def restore_tone(self, path, o):
        self.stdout.write(f"restored {E.restore_tones(_read(path))}")
