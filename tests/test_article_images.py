import json
from copy import deepcopy
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

from django.apps import apps
from django.core.management import call_command
from django.db import connection
from django.test import TestCase, override_settings
from django.test.utils import CaptureQueriesContext
from django.utils import timezone

from server.article_images import ImageManifestError, set_article_images
from server.models import Article, ArticleImage, ArticleReaction, ArticleView, SavedArticle, UserPublisherFollow
from server.news_import import import_dataset
from tests import test_news_api as api_fixtures
from tests import test_news_import as import_fixtures

BASE = "https://images.example.supabase.co/storage/v1/object/public/article-images"
IMAGE = {"url": BASE + "/articles/photo-v1.webp", "width": 1280, "height": 853, "caption": "사진 제공: 테스트", "body_offset": 0, "alt_text": None}


@override_settings(ARTICLE_IMAGE_BASE_URL=BASE)
class ArticleImageTests(TestCase):
    _article = api_fixtures.NewsApiTests._article
    _finding = api_fixtures.NewsApiTests._finding
    _comparison = api_fixtures.NewsApiTests._comparison

    def setUp(self):
        api_fixtures.NewsApiTests.setUp(self)
        self._comparison(self._finding(), self.target)
        self.directory = TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.backup_number = 0

    def backup(self):
        self.backup_number += 1
        return Path(self.directory.name) / f"restore-{self.backup_number}.json"

    def manifest(self, images=None, article=None):
        article = article or self.source
        return {"articles": [{"article_id": str(article.id), "content_hash": article.content_hash,
                              "images": deepcopy([IMAGE] if images is None else images)}]}

    def apply(self, manifest):
        return set_article_images(manifest, backup_path=self.backup())

    def protected_graph(self):
        result = {}
        for model in apps.get_app_config("server").get_models():
            if model is ArticleImage:
                continue
            fields = [field.name for field in model._meta.fields]
            result[model.__name__] = list(model.objects.order_by("pk").values(*fields))
        return result

    def test_registration_preserves_complete_graph_and_analysis_response(self):
        SavedArticle.objects.create(user=self.user, article=self.source)
        UserPublisherFollow.objects.create(user=self.user, publisher=self.yna)
        ArticleReaction.objects.create(user=self.user, article=self.source, kind="LIKE", reacted_at=timezone.now())
        ArticleView.objects.create(article=self.source, viewer_key="a" * 64, last_viewed_at=timezone.now())
        before = self.protected_graph()
        analysis_path = f"/api/v1/articles/{self.source.id}/analysis"
        analysis = self.client.get(analysis_path).content
        images = [IMAGE, {**IMAGE, "body_offset": 7}, {**IMAGE, "body_offset": None}]
        counts = self.apply(self.manifest(images))
        self.assertEqual((counts.changed, counts.positioned, counts.unplaced), (1, 2, 1))
        self.assertEqual(self.protected_graph(), before)
        self.assertEqual(self.client.get(analysis_path).content, analysis)
        ids = list(self.source.images.values_list("id", flat=True))
        with CaptureQueriesContext(connection) as queries:
            self.assertEqual(self.apply(self.manifest(images)).unchanged, 1)
        self.assertFalse(any(any(word in q["sql"] for word in ("UPDATE ", "INSERT ", "DELETE ")) for q in queries))
        self.assertEqual(list(self.source.images.values_list("id", flat=True)), ids)
        self.assertEqual(self.protected_graph(), before)

    def test_ordered_replace_clear_aliases_and_disjoint_counts(self):
        self.apply(self.manifest())
        replacement = {**IMAGE, "url": BASE + "/articles/photo-v2.webp", "body_offset": len(self.source.body_text)}
        del replacement["caption"]
        manifest = {"articles": [{"canonical_url": self.source.canonical_url,
                                   "content_hash": self.source.content_hash, "images": [replacement]},
                                  {"article_id": str(self.target.id), "content_hash": self.target.content_hash, "images": []}]}
        counts = self.apply(manifest)
        self.assertIsNone(self.source.images.get().caption)
        self.assertEqual((counts.changed, counts.unchanged), (1, 1))
        same_boundary = [{**IMAGE, "body_offset": 7}, {**replacement, "body_offset": 7}]
        self.apply(self.manifest(same_boundary))
        self.assertEqual(list(self.source.images.values_list("display_order", "url")), [(0, IMAGE["url"]), (1, replacement["url"])])
        self.apply(self.manifest(list(reversed(same_boundary))))
        self.assertEqual(self.source.images.first().url, replacement["url"])
        self.assertEqual(self.apply(self.manifest([])).cleared, 1)
        self.assertEqual(self.source.images.count(), 0)
        self.assertEqual(self.apply(self.manifest([])).unchanged, 1)
        self.assertEqual(self.apply({"articles": []}).changed, 0)

    def test_invalid_batch_is_atomic_and_dry_run_has_no_side_effect(self):
        bad_images = [False, {}, {**IMAGE, "width": 0}, {**IMAGE, "height": -1},
                      {**IMAGE, "width": True}, {**IMAGE, "width": 1.5}, {**IMAGE, "caption": 1},
                      {**IMAGE, "alt_text": False}, {**IMAGE, "body_offset": True},
                      {**IMAGE, "body_offset": -1}, {**IMAGE, "body_offset": 100000},
                      {k: v for k, v in IMAGE.items() if k != "body_offset"}]
        bad_urls = ["http://images.example.supabase.co/a", BASE + "/a?", BASE + "/a#",
                    BASE + "/a?token=secret", BASE.replace("https://", "https://user:pass@") + "/a",
                    BASE.replace("article-images", "other-bucket") + "/a", BASE + "-other/a",
                    "https://elsewhere.example/a.jpg", BASE + "/../a", BASE + "/%2e%2e/a"]
        bad_images += [{**IMAGE, "url": url} for url in bad_urls]
        invalid_entries = [{"article_id": str(self.target.id), "content_hash": self.target.content_hash, "images": [image]} for image in bad_images]
        invalid_entries += [
            {"article_id": str(self.target.id), "content_hash": self.target.content_hash},
            {"article_id": "not-uuid", "content_hash": self.target.content_hash, "images": []},
            {"canonical_url": "https://missing.example/a", "content_hash": self.target.content_hash, "images": []},
            {"article_id": str(self.source.id), "canonical_url": self.target.canonical_url, "content_hash": self.source.content_hash, "images": []},
            {"canonical_url": self.source.canonical_url, "content_hash": self.source.content_hash, "images": []},
            {"article_id": str(self.target.id), "content_hash": "stale", "images": []},
            {"article_id": str(self.target.id), "content_hash": self.target.content_hash, "images": None},
            {"article_id": str(self.target.id), "content_hash": self.target.content_hash, "image": IMAGE},
            {"article_id": str(self.target.id), "content_hash": self.target.content_hash, "images": [{**IMAGE, "body_offset": 7}, IMAGE]},
        ]
        for invalid in invalid_entries:
            with self.subTest(invalid=invalid):
                manifest = self.manifest()
                manifest["articles"].append(invalid)
                with self.assertRaises(ImageManifestError):
                    self.apply(manifest)
                self.assertEqual(ArticleImage.objects.count(), 0)
        path = self.backup()
        self.assertEqual(set_article_images(self.manifest(), dry_run=True, backup_path=path).changed, 1)
        self.assertFalse(path.exists())
        self.assertEqual(ArticleImage.objects.count(), 0)

    def test_backup_failure_and_late_write_failure_roll_back(self):
        occupied = self.backup()
        occupied.write_text("existing restore point")
        with self.assertRaises(FileExistsError):
            set_article_images(self.manifest(), backup_path=occupied)
        self.assertEqual(occupied.read_text(), "existing restore point")
        with patch("server.article_images._write_backup", side_effect=OSError("disk full")):
            with self.assertRaises(OSError):
                self.apply(self.manifest())
        batch = self.manifest()
        batch["articles"] += self.manifest(article=self.target)["articles"]
        original = ArticleImage.objects.bulk_create
        calls = 0
        def fail_second(rows):
            nonlocal calls
            calls += 1
            if calls == 2:
                raise RuntimeError("injected write failure")
            return original(rows)
        with patch("server.article_images.ArticleImage.objects.bulk_create", side_effect=fail_second):
            with self.assertRaises(RuntimeError):
                self.apply(batch)
        self.assertEqual(ArticleImage.objects.count(), 0)

    def test_restore_preserves_intervening_analysis_and_rejects_changed_body(self):
        self.apply(self.manifest())
        restore = self.backup()
        set_article_images(self.manifest([{**IMAGE, "body_offset": None}]), backup_path=restore)
        Article.objects.filter(pk=self.source.pk).update(frame_context={"new_analysis": "keep"})
        self.apply(json.loads(restore.read_text()))
        self.source.refresh_from_db()
        self.assertEqual(self.source.images.get().body_offset, 0)
        self.assertEqual(self.source.frame_context, {"new_analysis": "keep"})
        Article.objects.filter(pk=self.source.pk).update(content_hash="changed")
        with self.assertRaises(ImageManifestError):
            self.apply(json.loads(restore.read_text()))
        path = Path(self.directory.name) / "input.json"
        self.source.refresh_from_db()
        path.write_text(json.dumps(self.manifest()))
        output = StringIO()
        call_command("set_article_images", path, dry_run=True, stdout=output)
        self.assertIn("changed=0 cleared=0 unchanged=1", output.getvalue())

    def test_registration_never_calls_analysis_import_hydration_or_http(self):
        with patch("server.news_import.import_dataset", side_effect=AssertionError("analysis import")), \
             patch("server.news_import.replace_news_dataset", side_effect=AssertionError("replace")), \
             patch("server.news_import.hydrate_articles", side_effect=AssertionError("hydrate")), \
             patch("httpx.Client.request", side_effect=AssertionError("HTTP")):
            self.assertEqual(self.apply(self.manifest()).changed, 1)

    def test_detail_images_and_summary_thumbnails_preserve_text_and_query_bounds(self):
        paths = ["/api/v1/articles", "/api/v1/articles?q=정책", "/api/v1/stories", "/api/v1/publishers"]
        def without_thumbnails(value):
            if isinstance(value, list):
                return [without_thumbnails(item) for item in value]
            if isinstance(value, dict):
                return {key: without_thumbnails(item) for key, item in value.items() if key != "thumbnail_url"}
            return value
        before = [without_thumbnails(self.client.get(path).json()) for path in paths]
        for images in ([], [IMAGE], [IMAGE, {**IMAGE, "body_offset": 7}, {**IMAGE, "body_offset": None}]):
            self.apply(self.manifest(images))
            with CaptureQueriesContext(connection) as queries, patch("socket.create_connection", side_effect=AssertionError("network")):
                detail = self.client.get(f"/api/v1/articles/{self.source.id}").json()
            self.assertLessEqual(len(queries), 2)
            self.assertEqual(detail["images"], images)
            expected = images[0]["url"] if images else None
            self.assertEqual(detail["thumbnail_url"], expected)
            summaries = self.client.get("/api/v1/articles").json()["items"]
            source = next(row for row in summaries if row["id"] == str(self.source.id))
            self.assertEqual(source["thumbnail_url"], expected)
            self.assertNotIn("images", source)
            self.assertEqual([without_thumbnails(self.client.get(path).json()) for path in paths], before)
        replacement = {**IMAGE, "url": BASE + "/first.webp", "body_offset": None}
        self.apply(self.manifest([replacement, IMAGE]))
        self.assertEqual(self.client.get(f"/api/v1/articles/{self.source.id}").json()["thumbnail_url"], replacement["url"])
        self.apply(self.manifest([{**IMAGE, "url": BASE + "/other.webp"}], article=self.target))
        self.apply(self.manifest([]))
        self.assertEqual(self.client.get(f"/api/v1/articles/{self.source.id}").json()["images"], [])
        self.assertEqual(len(self.client.get(f"/api/v1/articles/{self.target.id}").json()["images"]), 1)
        SavedArticle.objects.create(user=self.user, article=self.source)
        self.assertNotIn("images", self.client.get("/api/v1/saved-articles", **self.auth).json()["items"][0])
        with CaptureQueriesContext(connection) as queries:
            self.client.get("/api/v1/articles")
        self.assertEqual(len(queries), 1)
        self.assertTrue(all('"body_text"' not in q["sql"] for q in queries))

    def test_thumbnail_projection_is_bounded_and_publisher_previews_are_capped(self):
        from datetime import timedelta
        candidates = []
        for index in range(8):
            article = self._article(publisher=self.yna, title=f"최근 기사 {index}", body="원문 그대로",
                published_at=timezone.now() + timedelta(minutes=index), url=f"https://news.example/new-{index}")
            ArticleImage.objects.create(article=article, display_order=0, **{**IMAGE, "body_offset": None})
            candidates.append(article)
        with CaptureQueriesContext(connection) as queries, patch("socket.create_connection", side_effect=AssertionError("network")):
            result = self.client.get("/api/v1/publishers").json()
        self.assertEqual(len(queries), 2)
        self.assertTrue(all('"body_text"' not in q["sql"] for q in queries))
        previews = next(row["recent_articles"] for row in result["items"] if row["code"] == self.yna.code)
        self.assertEqual([row["id"] for row in previews], [str(row.id) for row in reversed(candidates[-5:])])
        self.assertTrue(all(row["thumbnail_url"] == IMAGE["url"] and "images" not in row for row in previews))
        SavedArticle.objects.create(user=self.user, article=candidates[-1])
        with self.assertNumQueries(2):
            saved = self.client.get("/api/v1/saved-articles", **self.auth).json()["items"]
        self.assertEqual(saved[0]["thumbnail_url"], IMAGE["url"])
        ArticleImage.objects.filter(article=candidates[-1]).update(url="http://invalid.example/photo")
        items = self.client.get("/api/v1/articles").json()["items"]
        self.assertIsNone(next(row for row in items if row["id"] == str(candidates[-1].id))["thumbnail_url"])

    def test_analysis_reimport_preserves_images_and_new_articles_start_empty(self):
        import_fixtures.NewsDatasetImportTests.setUp(self)
        import_dataset(self.dataset, dataset_hash="a" * 64)
        imported = Article.objects.get(canonical_url="https://news.example.com/a")
        self.assertFalse(imported.images.exists())
        self.apply(self.manifest(article=imported))
        ids = list(imported.images.values_list("id", flat=True))
        import_dataset(self.dataset, dataset_hash="a" * 64)
        self.assertEqual(list(imported.images.values_list("id", flat=True)), ids)

    def test_unicode_positions_unknown_placement_and_shared_asset_deletion(self):
        Article.objects.filter(pk=self.source.pk).update(body_text="첫😀문단.\n\n둘째.")
        self.source.refresh_from_db()
        images = [IMAGE, {**IMAGE, "body_offset": 7}, {**IMAGE, "body_offset": len(self.source.body_text)}, {**IMAGE, "body_offset": None}]
        counts = self.apply(self.manifest(images))
        self.assertEqual((counts.positioned, counts.unplaced), (3, 1))
        self.apply(self.manifest(article=self.target))
        # Delete only the unreferenced article; source findings/target comparisons deliberately protect reviewed rows.
        third = self._article(publisher=self.yna, title="three", body="body", published_at=timezone.now(), url="https://example.com/three")
        self.apply(self.manifest(article=third))
        third.delete()
        self.assertEqual(self.target.images.get().url, IMAGE["url"])
        self.assertEqual(self.source.images.count(), 4)
