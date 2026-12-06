"""Prepare/apply/restore a private, evidence-checked terminal footer correction."""
import json
from pathlib import Path

from django.core.exceptions import ValidationError
from django.core.management.base import BaseCommand, CommandError

from server.article_footer_repair import apply_manifest, prepare_manifest


class Command(BaseCommand):
    help = "Suffix-only source correction. Dry run by default; no network or models."

    def add_arguments(self, parser):
        modes = parser.add_mutually_exclusive_group(required=True)
        modes.add_argument("--prepare", type=Path)
        modes.add_argument("--manifest", type=Path)
        modes.add_argument("--restore", type=Path)
        parser.add_argument("--apply", action="store_true")
        parser.add_argument("--backup", type=Path)

    def handle(self, *args, **options):
        try:
            if options["prepare"]:
                if options["apply"] or options["backup"]:
                    raise ValueError("prepare cannot apply changes")
                manifest = prepare_manifest(options["prepare"])
                self.stdout.write(f"Prepared {len(manifest['entries'])}; excluded {len(manifest['excluded'])}; no database writes")
                return
            path = options["manifest"] or options["restore"]
            count = apply_manifest(json.loads(path.read_text()), apply=options["apply"],
                                   backup=options["backup"], restore=bool(options["restore"]))
            self.stdout.write(f"{'Applied' if options['apply'] else 'Dry run:'} {count} footer corrections")
        except (OSError, ValueError, KeyError, TypeError, ValidationError) as exc:
            raise CommandError(str(exc)) from exc
