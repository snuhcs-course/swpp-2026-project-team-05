"""Put the reviewed v6 events into the team database through the validated import, and take them out again.

DATABASE_URL comes from the environment only (never written anywhere). The server code is the feat/link-analysis-v6
worktree (main plus the link feature, no model or migration changes).

  db_news_v6.py subset <with-bodies dataset> <out> <min> <max>   events whose highlight count is in range, bodies kept
  db_news_v6.py check <dataset> <snapshot.json>                  read only: pending migrations, what already exists,
                                                                 counts; writes the snapshot revert needs
  db_news_v6.py align <dataset> <out>                            existing publishers given their stored values
  db_news_v6.py import <dataset> [--dry-run]                     news_import.import_dataset in one transaction
                                                                 (no replace); --dry-run rolls back
  db_news_v6.py revert <snapshot.json>                           removes the imported clusters, their articles, and
                                                                 the publishers the import created
  db_news_v6.py migrate <migration name> [--plan]                applies the server app's migrations up to that one
                                                                 (--plan only prints them)
  db_news_v6.py backup <dataset> <backup.json>                   read only: every cluster of the dataset that already
                                                                 exists, exported as it is stored (one dataset revision
                                                                 per cluster, bodies included), and which of the
                                                                 dataset's articles and clusters are new
  db_news_v6.py restore <backup.json> [--dry-run]                deletes the new articles and clusters, re-imports the
                                                                 backed-up clusters as they were, and removes the
                                                                 publishers nothing uses any more that were new
"""
import copy
import json
import os
import sys
from pathlib import Path

SERVER = os.environ.get("FRAMELESS_SERVER_DIR", str(Path(__file__).resolve().parents[2]))  # the repository root
sys.path.insert(0, SERVER)
os.environ.setdefault("DJANGO_SETTINGS_MODULE", "server.settings")
sys.stdout.reconfigure(encoding="utf-8")


def setup():
    import django
    if not os.environ.get("DATABASE_URL") and os.environ.get("FRAMELESS_USE_SQLITE") != "1":
        raise SystemExit("DATABASE_URL is not set")  # a local rehearsal sets FRAMELESS_USE_SQLITE and its path
    django.setup()


def subset(src: Path, out: Path, low: int, high: int) -> None:
    data = json.loads(src.read_text(encoding="utf-8"))
    clusters = [c for c in data["clusters"] if low <= len(c["findings"]) <= high]
    used = {a["publisher"] for c in clusters for a in c["articles"]}
    out.write_text(json.dumps({**data, "publishers": [p for p in data["publishers"] if p["code"] in used],
                               "clusters": copy.deepcopy(clusters)}, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"clusters {len(clusters)}, findings {sum(len(c['findings']) for c in clusters)}, "
          f"comparisons {sum(len(f['comparisons']) for c in clusters for f in c['findings'])}")


def counts() -> dict:
    from server.models import Article, ExpressionFinding, FindingComparison, Publisher, StoryCluster
    return {"clusters": StoryCluster.objects.count(), "articles": Article.objects.count(),
            "findings": ExpressionFinding.objects.count(), "comparisons": FindingComparison.objects.count(),
            "publishers": Publisher.objects.count()}


def check(path: Path, snapshot: Path) -> None:
    setup()
    from django.db import connection
    from django.db.migrations.executor import MigrationExecutor
    from server.models import Article, Publisher, StoryCluster
    from server.news_import import _stable_uuid
    data = json.loads(path.read_text(encoding="utf-8"))
    plan = MigrationExecutor(connection).migration_plan(MigrationExecutor(connection).loader.graph.leaf_nodes())
    keys = [c["key"] for c in data["clusters"]]
    urls = [a["canonical_url"] for c in data["clusters"] for a in c["articles"]]
    codes = [p["code"] for p in data["publishers"]]
    existing_clusters = [k for k in keys if StoryCluster.objects.filter(id=_stable_uuid("cluster", k)).exists()]
    existing_articles = list(Article.objects.filter(canonical_url__in=urls).values_list("canonical_url", flat=True))
    existing_codes = list(Publisher.objects.filter(code__in=codes).values_list("code", flat=True))
    before = counts()
    snapshot.write_text(json.dumps({"dataset": str(path), "cluster_keys": keys, "article_urls": urls,
                                    "publisher_codes": codes, "publishers_existing_before": existing_codes,
                                    "clusters_existing_before": existing_clusters,
                                    "articles_existing_before": existing_articles, "counts_before": before},
                                   ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"pending migrations: {len(plan)}")
    print(f"counts before: {before}")
    print(f"our clusters already there: {len(existing_clusters)} / {len(keys)}; our articles already there: "
          f"{len(existing_articles)} / {len(urls)}; our publishers already there: {len(existing_codes)} / {len(codes)}")


def align(path: Path, out: Path) -> None:
    """The dataset with every publisher that already exists given its stored values (name, domain, logo, active,
    display order), so the import's update_or_create leaves those rows exactly as they are; new publishers go after
    the last display order. Read only."""
    setup()
    from django.db.models import Max
    from server.models import Publisher
    data = json.loads(path.read_text(encoding="utf-8"))
    stored = {p.code: p for p in Publisher.objects.filter(code__in=[x["code"] for x in data["publishers"]])}
    next_order = (Publisher.objects.aggregate(m=Max("display_order"))["m"] or 0) + 1
    rows = []
    for item in data["publishers"]:
        p = stored.get(item["code"])
        if p is not None:
            rows.append({"code": p.code, "name_ko": p.name_ko, "domain": p.domain, "logo_url": p.logo_url,
                         "is_active": p.is_active, "display_order": p.display_order})
        else:
            rows.append({**item, "display_order": next_order})
            next_order += 1
    out.write_text(json.dumps({**data, "publishers": rows}, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"publishers kept as stored {len(stored)}, new {len(rows) - len(stored)}")


def run_import(path: Path, dry_run: bool) -> None:
    setup()
    from django.db import transaction
    from server.news_import import dataset_digest, import_dataset
    data = json.loads(path.read_text(encoding="utf-8"))
    with transaction.atomic():
        result = import_dataset(data, dataset_hash=dataset_digest(data), dry_run=dry_run)
        if dry_run:
            transaction.set_rollback(True)
    print(f"{'dry run (rolled back)' if dry_run else 'imported'}: clusters {result.clusters}, articles {result.articles}, "
          f"findings {result.findings}, comparisons {result.comparisons}, publishers {result.publishers}")
    print(f"counts now: {counts()}")


def revert(snapshot_path: Path) -> None:
    setup()
    from django.db import transaction
    from server.models import Article, Publisher, StoryCluster
    from server.news_import import _stable_uuid
    snap = json.loads(snapshot_path.read_text(encoding="utf-8"))
    if snap["clusters_existing_before"] or snap["articles_existing_before"]:
        raise SystemExit("some clusters or articles existed before the import; revert them by hand")
    with transaction.atomic():
        articles = Article.objects.filter(canonical_url__in=snap["article_urls"])
        n_articles = articles.count()
        articles.delete()
        clusters = StoryCluster.objects.filter(id__in=[_stable_uuid("cluster", k) for k in snap["cluster_keys"]])
        n_clusters = clusters.count()
        clusters.delete()
        created = set(snap["publisher_codes"]) - set(snap["publishers_existing_before"])
        unused = Publisher.objects.filter(code__in=created, articles__isnull=True)
        n_publishers = unused.count()
        unused.delete()
    print(f"removed articles {n_articles}, clusters {n_clusters}, publishers {n_publishers}; counts now: {counts()}; "
          f"before the import: {snap['counts_before']}")


def migrate(target: str, plan_only: bool) -> None:
    setup()
    from django.core.management import call_command
    call_command("migrate", "server", target, plan=True)
    if not plan_only:
        call_command("migrate", "server", target)
        print("applied")


def _publisher_row(p) -> dict:
    return {"code": p.code, "name_ko": p.name_ko, "domain": p.domain, "logo_url": p.logo_url,
            "is_active": p.is_active, "display_order": p.display_order}


def export_cluster(key: str) -> dict | None:
    """One stored cluster as a dataset revision that import_dataset restores exactly (articles, feed flags, economic
    lens, propositions, findings and comparisons). Reads no column a pending migration adds."""
    from server.models import Article, ExpressionFinding, FindingComparison, StoryCluster
    from server.news_import import _stable_uuid
    from django.db.models import Prefetch
    cluster = StoryCluster.objects.defer("issue_table").filter(id=_stable_uuid("cluster", key)).first()
    if cluster is None:
        return None
    arts = list(Article.objects.defer("frame_context").filter(story_cluster=cluster).select_related("publisher"))
    key_of = {a.id: f"a-{a.id}" for a in arts}
    props, findings = {}, []
    comparisons = FindingComparison.objects.order_by("display_rank", "id")
    for f in (ExpressionFinding.objects.filter(article__story_cluster=cluster).select_related("shared_proposition")
              .prefetch_related(Prefetch("comparisons", queryset=comparisons))
              .order_by("article_id", "display_order", "source_sentence_start", "marker_start")):
        pk = str(f.shared_proposition_id) if f.shared_proposition_id else None
        if pk and pk not in props:
            props[pk] = {"key": pk, "normalized_proposition": f.shared_proposition.normalized_proposition,
                         "comparison_overview": f.shared_proposition.comparison_overview}
        findings.append({
            "key": str(f.id), "article": key_of[f.article_id], "source_scope": f.source_scope,
            "source_sentence_text": f.source_sentence_text, "marker_text": f.marker_text,
            "categories": f.categories, "explanation": f.explanation, "display_order": f.display_order,
            "shared_proposition": pk,
            "comparisons": [{"target_article": key_of[c.target_article_id], "target_scope": c.target_scope,
                             "target_sentence_text": c.target_sentence_text,
                             "target_marker_text": c.target_marker_text, "target_owner": c.target_owner,
                             "target_speaker_label": c.target_speaker_label,
                             "comparison_summary": c.comparison_summary, "display_rank": c.display_rank}
                            for c in f.comparisons.all() if c.target_article_id in key_of]})
    publishers = {a.publisher.code: _publisher_row(a.publisher) for a in arts}
    return {"schema_version": 1, "analysis_version": cluster.analysis_version or "reviewed-v1",
            "publishers": list(publishers.values()),
            "clusters": [{"key": key, "internal_label": cluster.internal_label, "category": cluster.category,
                          "articles": [{"key": key_of[a.id], "publisher": a.publisher.code,
                                        "canonical_url": a.canonical_url, "source_article_id": a.source_article_id,
                                        "title": a.title, "body_text": a.body_text,
                                        "published_at": a.published_at.isoformat(), "visibility": a.visibility,
                                        "is_feed_visible": a.is_feed_visible, "economic_context": a.economic_context}
                                       for a in arts],
                          "propositions": list(props.values()), "findings": findings}]}


def backup(path: Path, out: Path) -> None:
    setup()
    from server.models import Article, Publisher
    data = json.loads(path.read_text(encoding="utf-8"))
    saved, new_keys = [], []
    for c in data["clusters"]:
        revision = export_cluster(c["key"])
        if revision is None:
            new_keys.append(c["key"])
        else:
            saved.append(revision)
    urls = [a["canonical_url"] for c in data["clusters"] for a in c["articles"]]
    stored = set(Article.objects.filter(canonical_url__in=urls).values_list("canonical_url", flat=True))
    saved_urls = {a["canonical_url"] for d in saved for a in d["clusters"][0]["articles"]}
    elsewhere = sorted(stored - saved_urls)  # stored in a cluster outside the dataset; the import would move them
    codes = [p["code"] for p in data["publishers"]]
    out.write_text(json.dumps({
        "dataset": str(path), "saved_clusters": saved, "new_cluster_keys": new_keys,
        "new_article_urls": [u for u in urls if u not in stored], "articles_in_other_clusters": elsewhere,
        "publishers_existing_before": list(Publisher.objects.filter(code__in=codes).values_list("code", flat=True)),
        "publisher_codes": codes, "counts_before": counts()}, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"saved clusters {len(saved)} ({sum(len(d['clusters'][0]['articles']) for d in saved)} articles, "
          f"{sum(len(d['clusters'][0]['findings']) for d in saved)} findings); new clusters {len(new_keys)}; "
          f"new articles {len(urls) - len(stored)}; articles stored in other clusters {len(elsewhere)}")


def restore(backup_path: Path, dry_run: bool) -> None:
    setup()
    from django.db import transaction
    from server.models import Article, Publisher, StoryCluster
    from server.news_import import _stable_uuid, dataset_digest, import_dataset
    snap = json.loads(backup_path.read_text(encoding="utf-8"))
    if snap["articles_in_other_clusters"]:
        raise SystemExit("some articles came from other clusters; restore them by hand")
    with transaction.atomic():
        removed = Article.objects.filter(canonical_url__in=snap["new_article_urls"]).delete()[1].get("server.Article", 0)
        clusters = StoryCluster.objects.filter(id__in=[_stable_uuid("cluster", k) for k in snap["new_cluster_keys"]])
        n_clusters = clusters.count()
        clusters.delete()
        for revision in snap["saved_clusters"]:
            import_dataset(revision, dataset_hash=dataset_digest(revision))
        created = set(snap["publisher_codes"]) - set(snap["publishers_existing_before"])
        unused = Publisher.objects.filter(code__in=created, articles__isnull=True)
        n_publishers = unused.count()
        unused.delete()
        now = counts()
        if dry_run:
            transaction.set_rollback(True)
    print(f"{'dry run (rolled back)' if dry_run else 'restored'}: removed articles {removed}, clusters {n_clusters}, "
          f"publishers {n_publishers}; re-imported {len(snap['saved_clusters'])} clusters; counts then {now}; "
          f"before the import: {snap['counts_before']}")


def feed_only(path: Path, snapshot: Path, dry_run: bool) -> None:
    """Only the dataset's clusters stay in the feed: every other feed article is taken out of it (is_feed_visible
    False; nothing is deleted). The snapshot lists them so feed-restore puts them back."""
    setup()
    from django.db import transaction
    from server.models import Article
    from server.news_import import _stable_uuid
    data = json.loads(path.read_text(encoding="utf-8"))
    keep = [_stable_uuid("cluster", c["key"]) for c in data["clusters"]]
    others = Article.objects.filter(is_feed_visible=True).exclude(story_cluster_id__in=keep)
    ids = [str(i) for i in others.values_list("id", flat=True)]
    by_category = {}
    for cat in others.values_list("category", flat=True):
        by_category[cat] = by_category.get(cat, 0) + 1
    if not dry_run:
        snapshot.write_text(json.dumps({"hidden_from_feed": ids}, indent=1), encoding="utf-8")
        with transaction.atomic():
            Article.objects.filter(id__in=ids).update(is_feed_visible=False)
    kept = Article.objects.filter(is_feed_visible=True, story_cluster_id__in=keep).count()
    print(f"{'dry run: would take' if dry_run else 'took'} {len(ids)} articles out of the feed {by_category}; "
          f"feed articles left: {kept}")


def feed_restore(snapshot: Path) -> None:
    setup()
    from server.models import Article
    ids = json.loads(snapshot.read_text(encoding="utf-8"))["hidden_from_feed"]
    n = Article.objects.filter(id__in=ids).update(is_feed_visible=True)
    print(f"put {n} articles back in the feed")


def feed_one(dataset: Path, out: Path) -> None:
    """Per dataset cluster, keep only the dataset's feed article in the feed; the others are hidden and listed in
    <out> (hidden_from_feed), which feed-restore puts back."""
    setup()
    from server.models import Article
    data = json.loads(dataset.read_text(encoding="utf-8"))
    from server.news_import import _stable_uuid
    keep = {a["canonical_url"] for c in data["clusters"] for a in c["articles"] if a.get("is_feed_visible")}
    clusters = [_stable_uuid("cluster", c["key"]) for c in data["clusters"]]
    extra = Article.objects.filter(story_cluster_id__in=clusters, is_feed_visible=True).exclude(canonical_url__in=keep)
    ids = [str(i) for i in extra.values_list("id", flat=True)]
    out.write_text(json.dumps({"hidden_from_feed": ids}, indent=1), encoding="utf-8")
    print(f"hid {extra.update(is_feed_visible=False)} older feed articles (ids in {out})")


def stats() -> None:
    """Read only: what the reader sees now, per category."""
    setup()
    from django.db.models import Count, Q
    from server.models import Article, NewsCategory, StoryCluster
    print(f"totals: {counts()}")
    for cat in NewsCategory.values:
        arts = Article.objects.filter(category=cat)
        feed = arts.filter(is_feed_visible=True, visibility="VISIBLE")
        clusters = StoryCluster.objects.filter(category=cat)
        with_findings = clusters.annotate(n=Count("articles__findings")).filter(n__gt=0).count()
        print(f"{cat:9} clusters {clusters.count():4} (with A-G {with_findings:3}, with issue table "
              f"{clusters.filter(issue_table__isnull=False).count():2}) | articles {arts.count():4} | "
              f"in feed {feed.count():3} | economic lens {arts.filter(economic_context__isnull=False).count():3}")


def feed_stats(out: Path) -> None:
    """Read only: per feed event, the outlets, issues, contested issues, A-G on the feed article, and its front."""
    setup()
    from server.models import Article, ExpressionFinding
    rows = []
    for a in Article.objects.filter(is_feed_visible=True, visibility="VISIBLE").select_related("story_cluster", "publisher"):
        c = a.story_cluster
        table = (c.issue_table if c else None) or {}
        issues = table.get("issues", [])
        contested = [i for i in issues if len({o.get("position") for o in i.get("outlets", [])
                                                if o.get("position") in i.get("positions", {})}) >= 2]
        framed = Article.objects.filter(story_cluster=c, frame_context__isnull=False).count() if c else 0
        front = (a.frame_context or {}).get("front") or {}
        rows.append({"category": a.category, "event": table.get("event") or a.title[:40], "publisher": a.publisher.name_ko,
                     "outlets": framed, "issues": len(issues), "contested": len(contested),
                     "facts": len(table.get("facts", [])),
                     "ag_on_feed_article": ExpressionFinding.objects.filter(article=a).count(),
                     "front": front.get("kind", "-")})
    rows.sort(key=lambda r: (r["category"], -r["contested"]))
    out.write_text(json.dumps(rows, ensure_ascii=False, indent=1), encoding="utf-8")
    for r in rows:
        print(f"{r['category'][:3]} | outlets {r['outlets']:2} | issues {r['issues']} (contested {r['contested']}) | "
              f"facts {r['facts']} | A-G {r['ag_on_feed_article']:2} | front {r['front']:8} | {str(r['event'])[:50]}")


def feed_points(out: Path) -> None:
    """Read only: every comparison point on each feed article, in the Reader's order (title first, then marker
    start); `shown` marks the ones the Android "비교 포인트" section shows (first 2 distinct)."""
    setup()
    from server.models import Article, ExpressionFinding, FindingComparison
    from django.db.models import Prefetch
    comparisons = FindingComparison.objects.order_by("display_rank", "id").select_related("target_article__publisher")
    rows = []
    for a in Article.objects.filter(is_feed_visible=True, visibility="VISIBLE").select_related("story_cluster", "publisher"):
        table = (a.story_cluster.issue_table if a.story_cluster else None) or {}
        points, seen = [], set()
        findings = (ExpressionFinding.objects.filter(article=a).prefetch_related(Prefetch("comparisons", queryset=comparisons)))
        for f in sorted(findings, key=lambda f: (0 if f.source_scope == "TITLE" else 1, f.marker_start or 0)):
            comps = [c for c in f.comparisons.all() if (c.target_marker_text or "").strip()]
            if not (f.marker_text or "").strip() or not comps:
                continue
            c = comps[0]
            key = (f.marker_text, c.target_article.publisher.code, c.target_marker_text)
            dup = key in seen
            seen.add(key)
            points.append({"categories": f.categories, "scope": f.source_scope, "marker": f.marker_text,
                           "sentence": f.source_sentence_text, "explanation": f.explanation,
                           "targets": [{"publisher": x.target_article.publisher.name_ko, "marker": x.target_marker_text,
                                        "sentence": x.target_sentence_text, "summary": x.comparison_summary}
                                       for x in comps],
                           "duplicate": dup})
        shown = 0
        for p in points:
            p["shown"] = not p["duplicate"] and shown < 2
            shown += p["shown"]
        rows.append({"category": a.category, "event": table.get("event") or "", "title": a.title,
                     "publisher": a.publisher.name_ko, "points": points})
    rows.sort(key=lambda r: (r["category"], r["event"] or r["title"]))
    out.write_text(json.dumps(rows, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"{len(rows)} feed articles, {sum(len(r['points']) for r in rows)} points, "
          f"{sum(1 for r in rows if not r['points'])} with none")


STANCE_CODE = {"찬성": "FAVOR", "반대": "AGAINST", "우려": "CONCERN", "기대": "OPTIMISM", "중립": "NEUTRAL"}


def econ_position(stances: Path, backup_out: Path, dry: bool) -> None:
    """Put event_stance.py's stance and summary on the economy articles as economic_context.position, and the event
    as its event. Articles are matched by publisher and title within ECONOMY; the old economic_context of every
    changed article goes to backup_out (restore with econ-position-restore)."""
    setup()
    from django.db import transaction
    from server.models import Article
    events = json.loads(stances.read_text(encoding="utf-8"))
    norm = lambda s: " ".join((s or "").split())
    pool = {}
    for a in Article.objects.filter(category="ECONOMY").select_related("publisher"):
        pool.setdefault((a.publisher.name_ko, norm(a.title)), []).append(a)
    backup, changes, unmatched = {}, [], []
    for ev in events:
        for r in ev["articles"]:
            hits = pool.get((r["publisher"], norm(r["title"])), [])
            if not hits:
                unmatched.append(f"{r['publisher']} | {r['title']}")
            for a in hits:
                old = a.economic_context
                ctx = dict(old or {"views": []})
                ctx["event"] = ev["event"]
                ctx["position"] = {"stance": STANCE_CODE[r["stance"]], "summary": r["summary"].strip()}
                backup[str(a.id)] = old
                changes.append((a, ctx, (old or {}).get("event")))
    print(f"matched {len(changes)} articles, unmatched {len(unmatched)}, "
          f"without a lens before {sum(1 for a, _, _ in changes if not a.economic_context)}")
    for u in unmatched:
        print("  unmatched:", u)
    for old_event in sorted({(o or "-", c['event']) for _, c, o in changes}):
        print("  event:", old_event[0], "->", old_event[1])
    if dry:
        return
    backup_out.write_text(json.dumps(backup, ensure_ascii=False, indent=1), encoding="utf-8")
    with transaction.atomic():
        for a, ctx, _ in changes:
            Article.objects.filter(id=a.id).update(economic_context=ctx)
    print(f"updated {len(changes)} (old values in {backup_out})")


def econ_position_restore(backup_in: Path) -> None:
    setup()
    from django.db import transaction
    from server.models import Article
    backup = json.loads(backup_in.read_text(encoding="utf-8"))
    with transaction.atomic():
        for article_id, old in backup.items():
            Article.objects.filter(id=article_id).update(economic_context=old)
    print(f"restored {len(backup)}")


def search_count(words: list[str]) -> None:
    """Read only: how many feed articles the app's search returns for each word (all categories)."""
    setup()
    from server.models import Article
    from server.news_queries import apply_article_search
    base = Article.objects.filter(is_feed_visible=True, visibility="VISIBLE")
    for w in words:
        print(w, apply_article_search(base, w).count())


if __name__ == "__main__":
    command = sys.argv[1]
    if command == "search-count":
        search_count(sys.argv[2:])
        sys.exit(0)
    if command == "econ-position":
        econ_position(Path(sys.argv[2]), Path(sys.argv[3]), "--dry-run" in sys.argv)
        sys.exit(0)
    if command == "econ-position-restore":
        econ_position_restore(Path(sys.argv[2]))
        sys.exit(0)
    if command == "feed-points":
        feed_points(Path(sys.argv[2]))
        sys.exit(0)
    if command == "feed-stats":
        feed_stats(Path(sys.argv[2]))
        sys.exit(0)
    if command == "feed-one":
        feed_one(Path(sys.argv[2]), Path(sys.argv[3]))
        sys.exit(0)
    if command == "stats":
        stats()
    if command == "feed-only":
        feed_only(Path(sys.argv[2]), Path(sys.argv[3]), "--dry-run" in sys.argv)
    elif command == "feed-restore":
        feed_restore(Path(sys.argv[2]))
    if command == "migrate":
        migrate(sys.argv[2], "--plan" in sys.argv)
    elif command == "backup":
        backup(Path(sys.argv[2]), Path(sys.argv[3]))
    elif command == "restore":
        restore(Path(sys.argv[2]), "--dry-run" in sys.argv)
    if command == "subset":
        subset(Path(sys.argv[2]), Path(sys.argv[3]), int(sys.argv[4]), int(sys.argv[5]))
    elif command == "check":
        check(Path(sys.argv[2]), Path(sys.argv[3]))
    elif command == "align":
        align(Path(sys.argv[2]), Path(sys.argv[3]))
    elif command == "import":
        run_import(Path(sys.argv[2]), "--dry-run" in sys.argv)
    elif command == "revert":
        revert(Path(sys.argv[2]))
