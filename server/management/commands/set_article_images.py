import json
from pathlib import Path

from django.core.management.base import BaseCommand, CommandError

from server.article_images import ImageManifestError, set_article_images


class Command(BaseCommand):
    help = "Validate/apply image-only metadata for existing articles; never fetches or edits analysis."

    def add_arguments(self, parser):
        parser.add_argument("path", type=Path)
        parser.add_argument("--dry-run", action="store_true")
        parser.add_argument("--backup", type=Path, help="New restore-manifest path; required for writes.")

    def handle(self, *args, **options):
        try:
            with options["path"].open(encoding="utf-8") as source:
                manifest = json.load(source)
            counts = set_article_images(manifest, backup_path=options["backup"], dry_run=options["dry_run"])
        except (ImageManifestError, OSError, ValueError) as exc:
            raise CommandError(str(exc)) from exc
        mode = "validated" if options["dry_run"] else "applied"
        self.stdout.write(f"{mode}: changed={counts.changed} cleared={counts.cleared} unchanged={counts.unchanged} "
                          f"positioned={counts.positioned} unplaced={counts.unplaced}")
