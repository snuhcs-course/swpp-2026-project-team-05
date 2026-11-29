import json
from copy import deepcopy
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory

from django.apps import apps
from django.core.management import call_command, CommandError
from django.test import TestCase

from server.article_body_formatting import validate_body_formatting, body_formatting_payload
from server.models import Article
from server.news_import import article_content_hash
from tests import test_news_api as api_fixtures


class ArticleBodyFormattingTests(TestCase):
    _article = api_fixtures.NewsApiTests._article
    _finding = api_fixtures.NewsApiTests._finding
    _comparison = api_fixtures.NewsApiTests._comparison

    def setUp(self):
        api_fixtures.NewsApiTests.setUp(self)
        for article in (self.source, self.target):
            article.content_hash = article_content_hash(article.title, article.body_text)
            article.save(update_fields=["content_hash"])
        self._comparison(self._finding(), self.target)

    def value(self, article=None):
        article = article or self.source
        return {"content_hash": article.content_hash,
                "ranges": [{"kind": "SUMMARY", "start": 0, "end": 5}]}

    def test_validation_and_safe_read_fallback(self):
        valid = self.value()
        self.source.body_formatting = valid
        self.assertEqual(body_formatting_payload(self.source), valid["ranges"])
        mutations = [None, [], "bad", {**valid, "content_hash": "stale"}]
        for row in [dict(kind="OTHER", start=0, end=5), dict(kind="CAPTION", start=True, end=5),
                    dict(kind="SUMMARY", start=4, end=4), dict(kind="SUMMARY", start=-1, end=2),
                    dict(kind="SUMMARY", start=0, end=999), dict(kind="SUMMARY", start=1.5, end=5)]:
            mutations.append({**valid, "ranges": [row]})
        mutations.append({**valid, "ranges": valid["ranges"] * 2})
        for malformed in mutations:
            with self.subTest(value=malformed):
                self.source.body_formatting = malformed
                self.assertEqual(body_formatting_payload(self.source), [])
                if malformed is not None:
                    with self.assertRaises(ValueError):
                        validate_body_formatting(malformed, title=self.source.title,
                            body=self.source.body_text, content_hash=self.source.content_hash)
        self.source.body_formatting = valid
        self.source.body_text += "changed without updating hash"
        self.assertEqual(body_formatting_payload(self.source), [])

    def protected_graph(self):
        return {model.__name__: list(model.objects.order_by("pk").values(*[
            f.name for f in model._meta.fields if not (model is Article and f.name == "body_formatting")
        ])) for model in apps.get_app_config("server").get_models()}

    def test_atomic_apply_backup_and_restore(self):
        def entry(article):
            return {"article_id": str(article.id), "content_hash": article.content_hash,
                    "body_formatting": self.value(article)}
        entries = [entry(self.source), entry(self.target)]
        protected = self.protected_graph()
        with TemporaryDirectory() as directory:
            manifest, backup, restored = (Path(directory) / name for name in ("manifest.json", "backup.json", "restored.json"))
            broken = deepcopy(entries)
            broken[1]["content_hash"] = "stale"
            manifest.write_text(json.dumps({"entries": broken}))
            with self.assertRaises(CommandError):
                call_command("apply_article_body_formatting", manifest, apply=True, backup=backup, stdout=StringIO())
            self.assertFalse(backup.exists())
            self.assertFalse(Article.objects.exclude(body_formatting=None).exists())
            manifest.write_text(json.dumps({"entries": entries}))
            call_command("apply_article_body_formatting", manifest, stdout=StringIO())
            self.assertFalse(Article.objects.exclude(body_formatting=None).exists())
            call_command("apply_article_body_formatting", manifest, apply=True, backup=backup, stdout=StringIO())
            self.assertEqual(backup.stat().st_mode & 0o777, 0o600)
            self.assertEqual(self.client.get(f"/api/v1/articles/{self.source.id}").json()["body_formatting"], self.value()["ranges"])
            self.assertEqual(self.protected_graph(), protected)
            with self.assertRaises(CommandError):
                call_command("apply_article_body_formatting", backup, apply=True, backup=backup, stdout=StringIO())
            call_command("apply_article_body_formatting", backup, apply=True, backup=restored, stdout=StringIO())
            self.assertFalse(Article.objects.exclude(body_formatting=None).exists())
            self.assertEqual(self.protected_graph(), protected)
