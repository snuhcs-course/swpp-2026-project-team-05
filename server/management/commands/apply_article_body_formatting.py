"""Apply reviewed presentation ranges without changing any source/analysis data."""
import json
import os
from pathlib import Path
from uuid import UUID

from django.core.management.base import BaseCommand, CommandError
from django.db import transaction

from server.article_body_formatting import validate_body_formatting
from server.models import Article


class Command(BaseCommand):
    help = "Validate a source-hash-bound formatting manifest (dry run unless --apply)."

    def add_arguments(self, parser):
        parser.add_argument("manifest", type=Path)
        parser.add_argument("--apply", action="store_true")
        parser.add_argument("--backup", type=Path)

    @transaction.atomic
    def handle(self, *args, **options):
        try:
            entries = json.loads(options["manifest"].read_text())["entries"]
            if not isinstance(entries, list):
                raise ValueError("entries must be a list")
            ids = [str(UUID(str(item["article_id"]))) for item in entries]
            if len(ids) != len(set(ids)):
                raise ValueError("duplicate article IDs")
            rows = {str(a.id): a for a in Article.objects.select_for_update().filter(id__in=ids).order_by("id")}
            changes, previous = [], []
            for entry in entries:
                article = rows[str(UUID(str(entry["article_id"])))]
                if article.content_hash != entry["content_hash"]:
                    raise ValueError("stored content changed; regenerate the reviewed manifest")
                value = validate_body_formatting(entry["body_formatting"], title=article.title,
                    body=article.body_text, content_hash=article.content_hash)
                if article.body_formatting == value:
                    continue
                previous.append({"article_id": str(article.id), "content_hash": article.content_hash,
                                 "body_formatting": article.body_formatting})
                article.body_formatting = value
                changes.append(article)
            if options["apply"]:
                if not options["backup"]:
                    raise ValueError("--apply requires a new --backup path")
                fd = os.open(options["backup"], os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
                with os.fdopen(fd, "w") as target:
                    json.dump({"entries": previous}, target, ensure_ascii=False)
                Article.objects.bulk_update(changes, ["body_formatting"])
            self.stdout.write(f"{'Applied' if options['apply'] else 'Dry run:'} {len(changes)} changes; {len(entries)} reviewed articles")
        except (OSError, ValueError, KeyError, TypeError) as exc:
            raise CommandError(str(exc)) from exc
