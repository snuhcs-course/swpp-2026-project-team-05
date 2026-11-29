"""Real row-lock behavior; run with tests.postgres_settings against isolated PostgreSQL."""
import json
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Event
from unittest import skipUnless
from unittest.mock import patch

from django.db import close_old_connections, connection
from django.test import TransactionTestCase, override_settings
from django.utils import timezone

from server import article_images
from server.models import Article, Publisher

BASE = "https://images.example.supabase.co/storage/v1/object/public/article-images"


@skipUnless(connection.vendor == "postgresql", "requires PostgreSQL row locks")
@override_settings(ARTICLE_IMAGE_BASE_URL=BASE)
class ArticleImagePostgresTests(TransactionTestCase):
    def test_overlapping_writers_backup_the_locked_predecessor(self):
        publisher = Publisher.objects.create(code="image-lock", name_ko="테스트", domain="example.com")
        article = Article.objects.create(publisher=publisher, canonical_url="https://example.com/locked",
                                         title="원문", body_text="변경하지 않는다", content_hash="a" * 64,
                                         category="POLITICS", published_at=timezone.now())
        locked, release, second_started = Event(), Event(), Event()
        original_backup = article_images._write_backup

        def backup(path, manifest):
            if Path(path).name == "first.json":
                locked.set()
                if not release.wait(5):
                    raise RuntimeError("test lock timed out")
            original_backup(path, manifest)

        def writer(version, path):
            close_old_connections()
            try:
                if version == 2:
                    second_started.set()
                return article_images.set_article_images({"articles": [{"article_id": str(article.id), "content_hash": article.content_hash, "images": [{
                    "url": f"{BASE}/photo-v{version}.webp", "width": 1200, "height": 800, "body_offset": 0,
                }]}]}, backup_path=path)
            finally:
                close_old_connections()

        with TemporaryDirectory() as directory, patch("server.article_images._write_backup", side_effect=backup):
            first_path, second_path = Path(directory) / "first.json", Path(directory) / "second.json"
            with ThreadPoolExecutor(max_workers=2) as pool:
                first = pool.submit(writer, 1, first_path)
                try:
                    self.assertTrue(locked.wait(5))
                    second = pool.submit(writer, 2, second_path)
                    self.assertTrue(second_started.wait(5))
                    self.assertFalse(second_path.exists())
                finally:
                    release.set()
                self.assertEqual(first.result(timeout=5).changed, 1)
                self.assertEqual(second.result(timeout=5).changed, 1)
            self.assertEqual(json.loads(first_path.read_text())["articles"][0]["images"], [])
            predecessor = json.loads(second_path.read_text())["articles"][0]["images"][0]
            self.assertEqual(predecessor["url"], BASE + "/photo-v1.webp")
        article.refresh_from_db()
        self.assertEqual(article.images.get().url, BASE + "/photo-v2.webp")
        self.assertEqual(article.body_text, "변경하지 않는다")
