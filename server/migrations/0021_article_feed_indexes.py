"""Indexes maintained by PostgreSQL as curated articles are written."""
from django.db import migrations, models


SEARCH_INDEXES = (("frameless_article_title_trgm", "title"),
                  ("frameless_article_body_trgm", "body_text"))


def create_search_indexes(apps, schema_editor):
    if schema_editor.connection.vendor != "postgresql":
        return
    quote = schema_editor.quote_name
    with schema_editor.connection.cursor() as cursor:
        # Supabase can have pg_trgm installed outside the public schema.
        cursor.execute("CREATE EXTENSION IF NOT EXISTS pg_trgm")
        cursor.execute(
            "SELECT n.nspname FROM pg_extension e JOIN pg_namespace n ON n.oid = e.extnamespace "
            "WHERE e.extname = 'pg_trgm'"
        )
        opclass = f"{quote(cursor.fetchone()[0])}.gin_trgm_ops"
        for name, column in SEARCH_INDEXES:
            # Recover safely if a prior concurrent build was interrupted.
            cursor.execute("SELECT indisvalid FROM pg_index WHERE indexrelid = to_regclass(%s)", [name])
            if cursor.fetchone() == (False,):
                cursor.execute(f"DROP INDEX CONCURRENTLY {quote(name)}")
            cursor.execute(
                f"CREATE INDEX CONCURRENTLY IF NOT EXISTS {quote(name)} "
                f"ON frameless_article USING gin (UPPER({quote(column)}::text) {opclass}) "
                "WHERE visibility = 'VISIBLE' AND is_feed_visible"
            )


def drop_search_indexes(apps, schema_editor):
    if schema_editor.connection.vendor == "postgresql":
        for name, _ in SEARCH_INDEXES:
            schema_editor.execute(f"DROP INDEX CONCURRENTLY IF EXISTS {schema_editor.quote_name(name)}")


class Migration(migrations.Migration):
    atomic = False
    dependencies = [("server", "0020_verified_social_auth")]
    operations = [
        migrations.RunPython(create_search_indexes, drop_search_indexes),
        migrations.AddIndex(
            model_name="article",
            index=models.Index(
                fields=["-published_at", "-id"],
                condition=models.Q(visibility="VISIBLE", is_feed_visible=True),
                name="frameless_article_latest",
            ),
        ),
    ]
