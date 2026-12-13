"""Exercise deployed settings and readiness without external services."""

import os
from pathlib import Path
from runpy import run_path
from unittest.mock import patch

from django.core.exceptions import ImproperlyConfigured
from django.db import OperationalError
from django.test import SimpleTestCase, TestCase


SETTINGS_FILE = Path(__file__).resolve().parents[1] / "server" / "settings.py"
DATABASE_URL = "postgresql://test@database.invalid/test"


class DeploymentSettingsTests(SimpleTestCase):
    def load_config(self, **env):
        with patch.dict(os.environ, env, clear=True):
            return run_path(str(SETTINGS_FILE))

    def test_vercel_production_fails_closed_without_django_environment_label(self):
        for deployment in ({"VERCEL_ENV": "production"}, {"VERCEL": "1"},
                           {"VERCEL": "1", "DJANGO_ENV": "typo"}):
            with self.subTest(deployment=deployment):
                config = self.load_config(
                    **deployment,
                    DJANGO_SECRET_KEY="test-only",
                    DATABASE_URL=DATABASE_URL,
                    VERCEL_URL="build.example.vercel.app",
                    VERCEL_BRANCH_URL="branch.example.vercel.app",
                    VERCEL_PROJECT_PRODUCTION_URL="project.vercel.app",
                    DJANGO_ALLOWED_HOSTS="api.example.com",
                )
                self.assertFalse(config["DEBUG"])
                self.assertTrue(config["SECURE_SSL_REDIRECT"])
                self.assertNotIn("DATABASE_URL", config)
                self.assertEqual(config["ALLOWED_HOSTS"], [
                    "api.example.com", "build.example.vercel.app",
                    "branch.example.vercel.app", "project.vercel.app",
                ])

    def test_missing_production_configuration_fails_at_startup(self):
        with self.assertRaisesMessage(ImproperlyConfigured, "DJANGO_SECRET_KEY"):
            self.load_config(VERCEL_ENV="production", DATABASE_URL=DATABASE_URL)
        with self.assertRaisesMessage(ImproperlyConfigured, "DATABASE_URL"):
            self.load_config(VERCEL_ENV="production", DJANGO_SECRET_KEY="test-only",
                             FRAMELESS_USE_SQLITE="1")

    def test_preview_has_no_debug_or_shared_local_key(self):
        config = self.load_config(VERCEL_ENV="preview", VERCEL_URL="preview.vercel.app")
        self.assertFalse(config["DEBUG"])
        self.assertIn("preview.vercel.app", config["ALLOWED_HOSTS"])
        self.assertNotEqual(config["SECRET_KEY"], self.load_config()["SECRET_KEY"])
        with self.assertRaisesMessage(ImproperlyConfigured, "DJANGO_SECRET_KEY"):
            self.load_config(VERCEL_ENV="preview", DATABASE_URL=DATABASE_URL)

    def test_explicit_production_and_local_sqlite_are_supported(self):
        config = self.load_config(DJANGO_ENV="production ", DJANGO_SECRET_KEY="test-only",
                                  DATABASE_URL=DATABASE_URL, DJANGO_ALLOWED_HOSTS="api.example.com")
        self.assertFalse(config["DEBUG"])
        self.assertEqual(config["ALLOWED_HOSTS"], ["api.example.com"])
        local = self.load_config(FRAMELESS_USE_SQLITE="1")
        self.assertTrue(local["DEBUG"])
        self.assertEqual(local["DATABASES"]["default"]["ENGINE"], "django.db.backends.sqlite3")


class ReadinessTests(TestCase):
    def test_empty_database_is_ready(self):
        with self.assertNumQueries(1):
            response = self.client.get("/api/ready")
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json(), {"status": "ready"})
        self.assertEqual(response["Cache-Control"], "no-store")

    def test_unavailable_database(self):
        for failure in (ImproperlyConfigured, OperationalError):
            with self.subTest(failure=failure), patch(
                "server.views.Article.objects.exists", side_effect=failure("private database diagnostics")
            ), self.assertLogs("server.views", level="WARNING") as log:
                response = self.client.get("/api/ready")
            self.assertEqual(response.status_code, 503)
            self.assertEqual(response.json(), {"status": "unavailable"})
            self.assertEqual(response["Cache-Control"], "no-store")
            self.assertNotIn("private database diagnostics", "\n".join(log.output))

    def test_rejects_non_get(self):
        with self.assertNumQueries(0):
            self.assertEqual(self.client.post("/api/ready").status_code, 405)
