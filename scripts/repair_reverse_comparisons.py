#!/usr/bin/env python3
"""Prepare/apply a private, additive repair proposal from a six-table backup.

DATABASE_URL is read only from the environment. No credential, article body or
analysis text is printed. --apply requires the original backup and a matching
proposal; no schema or service code changes are applied by this tool.
"""

import argparse
from datetime import datetime, timezone
import gzip
import json
import os
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from server.comparison_repair import TABLES, build_plan, digest, verify_plan


def private_json(path, value):
    with open(path, "x", encoding="utf-8", opener=lambda p, flags: os.open(p, flags, 0o600)) as handle:
        json.dump(value, handle, ensure_ascii=False, indent=2)


def capture(conn):
    from psycopg import sql
    return {key: [r[0] for r in conn.execute(
        sql.SQL("SELECT row_to_json(t) FROM {} t ORDER BY id").format(sql.Identifier(table)))]
        for key, table in TABLES.items()}


def apply(conn, snapshot, plan, journal_path):
    from psycopg import sql
    from psycopg.types.json import Jsonb
    with conn.transaction():
        conn.execute("SET LOCAL lock_timeout = '5s'")
        conn.execute("SET LOCAL statement_timeout = '30s'")
        conn.execute(sql.SQL("LOCK TABLE {} IN SHARE ROW EXCLUSIVE MODE").format(
            sql.SQL(", ").join(sql.Identifier(table) for table in TABLES.values())))
        verify_plan(snapshot, plan, capture(conn))
        private_json(journal_path, {"state": "prepared", "base_digest": digest(snapshot),
                                   "inserts": plan["inserts"], "evidence": plan["evidence"]})
        for key in ("propositions", "findings", "comparisons"):
            rows = plan["inserts"][key]
            if not rows:
                continue
            rows = [dict(row) for row in rows]
            if key == "propositions":
                for row in rows:
                    row["created_at"] = datetime.now(timezone.utc)
            columns = list(rows[0])
            statement = sql.SQL("INSERT INTO {} ({}) VALUES ({})").format(
                sql.Identifier(TABLES[key]),
                sql.SQL(", ").join(map(sql.Identifier, columns)),
                sql.SQL(", ").join(sql.Placeholder() for _ in columns))
            with conn.cursor() as cursor:
                cursor.executemany(statement, [
                    [Jsonb(row[col]) if col == "categories" else row[col] for col in columns]
                    for row in rows])
        after = capture(conn)
        for key, original in snapshot.items():
            inserted = {r["id"] for r in plan["inserts"].get(key, [])}
            if [r for r in after[key] if r["id"] not in inserted] != original:
                raise ValueError(f"Existing {key} changed; the repair was rolled back.")
            if len(after[key]) != len(original) + len(inserted):
                raise ValueError(f"Unexpected {key} count; the repair was rolled back.")
        if any(build_plan(after)["inserts"].values()):
            raise ValueError("Repair is not idempotent; the repair was rolled back.")
    # The pre-commit journal already contains every inserted ID, even if this
    # separate completion marker cannot be written after a successful commit.
    private_json(journal_path.with_suffix(".applied.json"), {"state": "applied"})


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--snapshot", type=Path, required=True)
    parser.add_argument("--plan", type=Path, required=True)
    parser.add_argument("--apply", action="store_true")
    parser.add_argument("--journal", type=Path)
    args = parser.parse_args()
    with gzip.open(args.snapshot, "rt", encoding="utf-8") as handle:
        snapshot = json.load(handle)
    if args.apply:
        if not args.journal:
            parser.error("--apply requires --journal")
        import psycopg
        plan = json.loads(args.plan.read_text())
        with psycopg.connect(os.environ["DATABASE_URL"], connect_timeout=8,
                             prepare_threshold=None, autocommit=True) as conn:
            apply(conn, snapshot, plan, args.journal)
    else:
        plan = build_plan(snapshot)
        private_json(args.plan, plan)
    print(json.dumps({"applied": args.apply,
                      "inserts": {key: len(rows) for key, rows in plan["inserts"].items()},
                      "skipped": plan["skipped"]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
