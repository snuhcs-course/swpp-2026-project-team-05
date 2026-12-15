"""Store the view cards on the articles of each event: every article's card from view_card_all.py ("cards") when the
event has them, else the feed article's card of angle_owner.py. A card goes into Article.frame_context["view_card"];
every other key of frame_context and every other article stays as stored.

Per event folder (matrix.json, angle_view.json with a card): the feed article is found in the database by canonical
URL (in the cluster holding most of the event's articles).

  view_card_db_patch.py rehearse <backup.json>       fresh SQLite test database: import the batch datasets, back up,
                                                      patch, check the API payload, restore, compare
  view_card_db_patch.py apply <backup.json> --yes     the configured database: back up frame_context, then patch
  view_card_db_patch.py restore <backup.json> --yes   the configured database: put the backed-up frame_context back
"""
import glob
import json
import os
import sys
from collections import Counter
from pathlib import Path

MODE, BACKUP = sys.argv[1], Path(sys.argv[2])
if MODE != "rehearse" and "--yes" not in sys.argv:
    sys.exit("apply and restore write to the configured database: pass --yes")
EVAL = Path(__file__).resolve().parent.parent
SERVER = EVAL.parent  # the repository root
if MODE == "rehearse":
    os.environ.pop("DATABASE_URL", None)  # never the remote database
    os.environ["FRAMELESS_USE_SQLITE"] = "1"
os.environ.setdefault("DJANGO_SETTINGS_MODULE", "server.settings")
sys.path[:0] = [str(SERVER)]
sys.stdout.reconfigure(encoding="utf-8")

import django  # noqa: E402

django.setup()
from django.db import connection, transaction  # noqa: E402

E = EVAL / "econ_events"
def rehearse_batches() -> list:
    """The imported datasets a rehearsal loads into its fresh test database (only `rehearse` needs them)."""
    return [next(p for p in (E / "event_issue_db" / name, E / name) if p.exists()) for name in
            ["event_issue_dataset_aligned.json"] + [f"event_issue_dataset_batch{n}_aligned.json" for n in (2, 3, 4, 5)]]


def norm(url: str) -> str:
    return (url or "").split("?")[0].replace("https://", "").replace("http://", "").rstrip("/")


def plan():
    from server.models import Article
    by_url = {}
    for a in Article.objects.only("id", "canonical_url", "story_cluster_id", "frame_context"):
        by_url.setdefault(norm(a.canonical_url), []).append(a)
    cards, stats = {}, Counter()
    for p in sorted(glob.glob(str(E / os.environ.get("EXPAND_BATCH", "ps_matrix*") / "*" / "angle_view.json"))):
        d = json.loads(Path(p).read_text(encoding="utf-8"))
        # every article's card from view_card_all.py when present, else the feed article's card only
        per_article = d.get("cards") or ({d["feed"]: d["card"]} if d.get("card") else {})
        if not per_article:
            stats["no card"] += 1
            continue
        m = json.loads((Path(p).parent / "matrix.json").read_text(encoding="utf-8"))
        hits = [by_url.get(norm(a["url"]), []) for a in m["articles"]]
        votes = Counter(x.story_cluster_id for xs in hits for x in xs)
        cid = votes.most_common(1)[0][0] if votes else None
        stored = {f"A{k}": next((x for x in xs if x.story_cluster_id == cid), None) for k, xs in enumerate(hits)}
        for aid, card in per_article.items():
            target = stored.get(aid)
            if target is None:
                stats["article not stored"] += 1
                continue
            if target.id in cards:
                stats["article already carded"] += 1
                continue
            groups = []
            for g in card.get("groups", []):
                items = []
                for it in g["items"]:
                    ids = [str(stored[a["article"]].id) for a in it["articles"] if stored.get(a["article"])]
                    stats["linked articles"] += len(ids)
                    stats["unlinked articles"] += len(it["articles"]) - len(ids)
                    if ids:
                        items.append({"label": it["label"], "articles": ids})
                groups.append({"side": g["side"], "title": g["title"], "items": items})
            cards[target.id] = (target, {"sentence": card["sentence"],
                                         "others": [{"label": o["label"], "count": o["count"]} for o in card["others"]],
                                         "groups": groups})
    stats["cards"] = len(cards)
    return cards, stats


def apply(cards) -> None:
    with transaction.atomic():
        for article, card in cards.values():
            article.frame_context = {**(article.frame_context or {}), "view_card": card}
            article.save(update_fields=["frame_context"])


def restore(saved: dict) -> None:
    from server.models import Article
    with transaction.atomic():
        for aid, value in saved.items():
            Article.objects.filter(id=aid).update(frame_context=value)


def payloads(ids):
    from server.models import Article
    from server.news_queries import article_analysis_payload
    out = {}
    for a in Article.objects.filter(id__in=ids).select_related("story_cluster"):
        p = article_analysis_payload(a)
        out[str(a.id)] = (p.get("view_card"), bool(p.get("frame")), len(p["findings"]))
    return out


if MODE == "rehearse":
    connection.creation.create_test_db(verbosity=0)
    from server.news_import import dataset_digest, import_dataset
    for path in rehearse_batches():
        ds = json.loads(path.read_text(encoding="utf-8"))
        import_dataset(ds, dataset_hash=dataset_digest(ds))

if MODE in ("rehearse", "apply"):
    cards, stats = plan()
    saved = {str(a.id): a.frame_context for a, _ in cards.values()}
    BACKUP.write_text(json.dumps(saved, ensure_ascii=False), encoding="utf-8")
    before = payloads(list(cards))
    print(f"plan: {dict(stats)} | already holding a frame_context: {sum(1 for v in saved.values() if v)}")
    apply(cards)
    after = payloads(list(cards))
    shown = sum(1 for v in after.values() if v[0])
    same = all(before[k][1:] == after[k][1:] for k in before)
    print(f"API: view_card on {shown}/{len(after)} | frame and findings unchanged: {same}")
    print("sample:", json.dumps(next(v[0] for v in after.values() if v[0]), ensure_ascii=False)[:900])
    print("API group articles:", sum(len(i["articles"]) for v in after.values() if v[0] for g in v[0]["groups"]
                                     for i in g["items"]))
    if MODE == "rehearse":
        restore(saved)
        print("restore check:", "identical" if payloads(list(cards)) == before else "DIFFERENT")
elif MODE == "restore":
    restore(json.loads(BACKUP.read_text(encoding="utf-8")))
    print("restored", BACKUP)
