"""Submission is local-only. The policy is exercised without external services."""

import os
from pathlib import Path
from runpy import run_path
from unittest.mock import patch

from django.test import TestCase, override_settings

from server.authentication import create_session
from server.models import UserAccount
from server.url_analysis_access import local_url_analysis_enabled


class UrlAnalysisAccessTests(TestCase):
    def test_submission_is_disabled_by_default_and_on_deployments(self):
        credentials = {"guest": {}}
        for username, is_developer in (("reader", False), ("developer", True)):
            user = UserAccount.objects.create(username=username, is_developer=is_developer)
            token, _ = create_session(user)
            credentials[username] = {"HTTP_AUTHORIZATION": f"Bearer {token}"}

        configurations = {
            "default": (False, False, False),
            "production": (True, False, True),
            "preview": (False, True, True),
        }
        with patch("server.views._analyze_request") as legacy, patch("server.api_v1._body") as staged:
            for name, (production, vercel, opt_in) in configurations.items():
                with override_settings(IS_PRODUCTION=production, IS_VERCEL_DEPLOYMENT=vercel,
                                       ENABLE_LOCAL_URL_ANALYSIS=opt_in):
                    for caller, headers in credentials.items():
                        for path in ("/api/analyze", "/api/v1/link-analyses"):
                            with self.subTest(environment=name, caller=caller, path=path):
                                with self.assertNumQueries(0):
                                    response = self.client.post(path, {"url": "https://example.com/article"},
                                                                content_type="application/json", **headers)
                                self.assertEqual(response.status_code, 404)
                                self.assertEqual(response.json()["error"]["code"], "ANALYSIS_DISABLED")
                                self.assertEqual(response["Cache-Control"], "no-store")
                                self.assertEqual(self.client.get(path, **headers).status_code, 404)
        legacy.assert_not_called()
        staged.assert_not_called()

    def test_deployment_signals_and_exact_local_opt_in(self):
        cases = (
            ({}, False),
            ({"FRAMELESS_ENABLE_LOCAL_URL_ANALYSIS": "true"}, False),
            ({"FRAMELESS_ENABLE_LOCAL_URL_ANALYSIS": "1"}, True),
            ({"FRAMELESS_ENABLE_LOCAL_URL_ANALYSIS": "1", "DJANGO_ENV": "production"}, False),
            ({"FRAMELESS_ENABLE_LOCAL_URL_ANALYSIS": "1", "VERCEL": "1"}, False),
            ({"FRAMELESS_ENABLE_LOCAL_URL_ANALYSIS": "1", "VERCEL_ENV": "production"}, False),
            ({"FRAMELESS_ENABLE_LOCAL_URL_ANALYSIS": "1", "VERCEL_ENV": "preview"}, False),
        )
        settings_file = Path(__file__).resolve().parents[1] / "server" / "settings.py"
        for env, expected in cases:
            with self.subTest(env=env), patch.dict(os.environ, {
                "DJANGO_SECRET_KEY": "test-only",
                "DATABASE_URL": "postgresql://test@database.invalid/test",
                **env,
            }, clear=True):
                config = run_path(str(settings_file))
                with override_settings(IS_PRODUCTION=config["IS_PRODUCTION"],
                                       IS_VERCEL_DEPLOYMENT=config["IS_VERCEL_DEPLOYMENT"],
                                       ENABLE_LOCAL_URL_ANALYSIS=config["ENABLE_LOCAL_URL_ANALYSIS"]):
                    self.assertEqual(local_url_analysis_enabled(), expected)

    @override_settings(IS_PRODUCTION=True, ENABLE_LOCAL_URL_ANALYSIS=True)
    @patch("server.views._missing_api_keys")
    def test_disabled_health_does_not_check_model_configuration(self, missing_keys):
        response = self.client.get("/api/health")
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json(), {
            "status": "ok", "analysis_ready": False, "missing_configuration": [],
        })
        missing_keys.assert_not_called()
