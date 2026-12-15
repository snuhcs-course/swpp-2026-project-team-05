"""Run the event analysis for several events, five at a time: event_matrix --lite, then issue_positions and
direct_ag --reporter side by side, then the code-only economic lens for economy events (evaluation only).

  run_events.py <out root> <runs.txt>   (lines: <slug>=<url>|<CATEGORY>)
"""
import os
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
PY = sys.executable
MODEL = os.environ.get("FRAMELESS_PIPELINE_MODEL", "claude-opus-5-5")
root = Path(sys.argv[1])
runs = [line.strip() for line in Path(sys.argv[2]).read_text(encoding="utf-8").splitlines() if line.strip()]


def step(slug: str, name: str, args: list) -> int:
    folder = root / slug
    with open(folder / f"{name}.log", "w", encoding="utf-8") as out, open(folder / f"{name}.err", "w", encoding="utf-8") as err:
        return subprocess.run([PY, *args], cwd=HERE, stdout=out, stderr=err).returncode


def one(run: str) -> str:
    spec, category = run.rsplit("|", 1)
    slug, url = spec.split("=", 1)
    started = time.monotonic()
    if step(slug, "run", ["event_matrix.py", str(root), str(root), MODEL, f"{slug}={url}", "--lite"]):
        return f"{slug}: event_matrix failed"
    folder = str(root / slug)
    with ThreadPoolExecutor(3) as ex:
        jobs = [ex.submit(step, slug, "pos", ["issue_positions.py", folder, MODEL]),
                ex.submit(step, slug, "ag", ["direct_ag.py", folder, MODEL, "--reporter"])]
        if category == "ECONOMY":
            jobs.append(ex.submit(step, slug, "econ", ["econ_event_lens.py", folder]))
        codes = [j.result() for j in jobs]
    return f"{slug}: {'ok' if not any(codes) else f'failed steps {codes}'} in {round(time.monotonic() - started)}s"


with ThreadPoolExecutor(int(sys.argv[3]) if len(sys.argv) > 3 else 5) as ex:
    for line in ex.map(one, runs):
        print(line, flush=True)
