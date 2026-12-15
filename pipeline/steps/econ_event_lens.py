"""Economic lens (code only) for the ten articles of one event analysed with event_matrix.py (evaluation only).

Writes the economic pipeline's inputs from matrix.json (each article as prepare_article returns it, as E1..E10, E1
the source; a golden event file with the event line and date), then runs econ_pipeline.py without --llm and
econ_lens.py, as the economy events of the team database were made.

  econ_event_lens.py <event folder>   -> <event folder>/econ/{articles/, event.json, out/lens_v3.json, ...}
"""
import json
import subprocess
import sys
from pathlib import Path

ARGS = sys.argv[1:]
sys.argv = sys.argv[:1] + [ARGS[0], "none"]  # link_batch setup only; no links
sys.path.insert(0, str(Path(__file__).resolve().parent))
import link_batch as B  # noqa: E402,F401  (setup only)
from server.analysis.v2.article_input import prepare_article  # noqa: E402

EVAL = Path(__file__).resolve().parent.parent
folder = Path(ARGS[0])
m = json.loads((folder / "matrix.json").read_text(encoding="utf-8"))
econ = folder / "econ"
(econ / "articles").mkdir(parents=True, exist_ok=True)
golden = {"event": {"event_label": m["event"], "event_date": ""}, "articles": []}
for k, meta in enumerate(m["articles"], 1):
    a = prepare_article(meta["url"])
    (econ / "articles" / f"E{k}.json").write_text(json.dumps(a, ensure_ascii=False), encoding="utf-8")
    golden["articles"].append({"id": f"E{k}", "publisher": a.get("publisher") or meta["publisher"]})
    if k == 1:
        golden["event"]["event_date"] = (a.get("published_at") or "")[:10]
(econ / "event.json").write_text(json.dumps(golden, ensure_ascii=False, indent=1), encoding="utf-8")
py = sys.executable
subprocess.run([py, "econ_pipeline.py", "--golden", str(econ / "event.json"), "--articles", str(econ / "articles"),
                "--out", str(econ / "out")], cwd=EVAL, check=True)
subprocess.run([py, "econ_lens.py", str(econ / "out"), str(econ / "articles"), str(econ / "event.json")],
               cwd=EVAL, check=True)
simple = json.loads((econ / "out" / "lens_simple.json").read_text(encoding="utf-8"))
print(f"{m['event']}: lens event «{simple['event']}», articles with a view {len(simple['articles'])} of "
      f"{len(golden['articles'])}")
for k, v in simple["articles"].items():
    print(f"  {k} {v['publisher']}: " + " · ".join(f"«{x['phrase']}» {x['label']}" for x in v["views"]))
