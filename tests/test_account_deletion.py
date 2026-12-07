from datetime import timedelta
import json
from unittest.mock import patch

from django.contrib.auth.hashers import make_password
from django.db import DatabaseError
from django.test import TestCase, override_settings
from django.utils import timezone

from server import auth_ownership as ownership
from server.authentication import create_session
from server.models import (Article, ArticleImage, ArticleReaction, ArticleView, AuthChallenge, AuthIdentity,
                           AuthSession, AuthThrottleBucket, ExpressionFinding, Publisher, SavedArticle,
                           StoryCluster, TrendState, UserAccount, UserPublisherFollow, AnalysisRecord)
from server.trends import viewer_key


@override_settings(AUTH_GOOGLE_CLIENT_ID="test-client")
class AccountDeletionTests(TestCase):
    password = "deletion-test-password-456"

    def setUp(self):
        self.user = UserAccount.objects.create(username="deleting", email="deleting@example.com",
                                               password_hash=make_password(self.password))
        self.other = UserAccount.objects.create(username="retained", email="retained@example.com",
                                                password_hash=make_password(self.password))
        self.token = create_session(self.user)[0]
        self.second_token = create_session(self.user)[0]
        self.other_token = create_session(self.other)[0]
        self.publisher = Publisher.objects.create(code="test", name_ko="테스트", domain="example.com")
        self.cluster = StoryCluster.objects.create(internal_label="사건", category="SOCIETY")
        self.article = Article.objects.create(publisher=self.publisher, story_cluster=self.cluster,
            canonical_url="https://example.com/article", title="공용 기사", body_text="공용 본문",
            content_hash="a" * 64, category="SOCIETY", published_at=timezone.now())
        ArticleImage.objects.create(article=self.article, display_order=0,
            url="https://example.com/image.webp", width=100, height=100, body_offset=0)
        ExpressionFinding.objects.create(article=self.article, source_scope="BODY", source_sentence_start=0,
            source_sentence_end=5, source_sentence_text="공용 본문", marker_start=0, marker_end=2,
            marker_text="공용", categories=["F"], explanation="공용 설명")
        for user in [self.user, self.other]:
            SavedArticle.objects.create(user=user, article=self.article)
            UserPublisherFollow.objects.create(user=user, publisher=self.publisher)
            ArticleReaction.objects.create(user=user, article=self.article, kind="LIKE", reacted_at=timezone.now())
            ArticleView.objects.create(article=self.article, viewer_key=viewer_key(user=user, guest_id=""), last_viewed_at=timezone.now())
            AnalysisRecord.objects.create(user=user, owner_key=str(user.pk), source_url="https://example.com/record",
                source_url_hash=str(user.pk), source_title="기록", result={}, execution_status="READY")
        self.identity = AuthIdentity.objects.create(user=self.user, provider="GOOGLE", subject="owner")
        self.protected = self.snapshot()

    def snapshot(self):
        return {model.__name__: list(model.objects.order_by("pk").values())
                for model in [Article, ArticleImage, ExpressionFinding, StoryCluster, Publisher]}

    def post(self, body, token=None, path="account/delete"):
        return self.client.post("/api/v1/auth/" + path, json.dumps(body), content_type="application/json",
                                HTTP_AUTHORIZATION="Bearer " + (token or self.token))

    def assert_retained(self):
        self.assertTrue(UserAccount.objects.filter(pk=self.other.pk).exists())
        self.assertEqual(self.snapshot(), self.protected)
        for model in [SavedArticle, UserPublisherFollow, ArticleReaction, AnalysisRecord]:
            self.assertEqual(model.objects.filter(user=self.other).count(), 1)
            self.assertFalse(model.objects.filter(user_id=self.user.pk).exists())
        self.assertEqual(ArticleView.objects.count(), 1)
        self.assertTrue(AuthSession.objects.filter(user=self.other).exists())

    def challenge(self):
        response = self.post({"provider": "GOOGLE", "action": "CLOSE"}, path="social/challenge")
        self.assertEqual(response.status_code, 200, response.content)
        return response.json()

    def social_delete(self, proof=None, **claims):
        proof = proof or self.challenge()
        with patch("server.auth_ownership.provider_claims", return_value={"sub": "owner", "nonce": proof["nonce"], **claims}):
            return self.post({"confirm": True, "challenge_id": proof["challenge_id"], "id_token": "local-fake-token"})

    def test_password_erases_only_owned_data_and_revokes_all_sessions(self):
        AuthChallenge.objects.create(purpose="SIGNUP", email=self.user.email, proof_hash="digest",
                                     expires_at=timezone.now() + timedelta(minutes=10))
        response = self.post({"confirm": True, "password": self.password})
        self.assertEqual(response.status_code, 204, response.content)
        self.assertEqual(response["Cache-Control"], "no-store")
        self.assertFalse(UserAccount.objects.filter(pk=self.user.pk).exists())
        self.assertFalse(AuthIdentity.objects.filter(user_id=self.user.pk).exists())
        self.assertFalse(AuthChallenge.objects.filter(email="deleting@example.com").exists())
        self.assert_retained()
        for token in [self.token, self.second_token]:
            self.assertEqual(self.client.get("/api/v1/auth/me", HTTP_AUTHORIZATION="Bearer " + token).status_code, 401)
        state = TrendState.objects.get(pk=1)
        self.assertIsNone(state.current_snapshot)
        self.assertIsNone(state.previous_snapshot)

    def test_linked_provider_can_delete_social_only_account_without_creating_identity(self):
        self.user.password_hash = make_password(None); self.user.save()
        response = self.social_delete()
        self.assertEqual(response.status_code, 204, response.content)
        self.assert_retained()
        self.assertFalse(AuthIdentity.objects.filter(subject="owner").exists())

    def test_validation_and_guest_never_erase(self):
        for body in [{}, {"confirm": False, "password": self.password}, {"confirm": True},
                     {"confirm": True, "password": 123}, {"confirm": True, "password": "x" * 129},
                     {"confirm": True, "password": self.password, "user_id": str(self.other.pk)}]:
            AuthThrottleBucket.objects.all().delete()
            self.assertEqual(self.post(body).status_code, 400)
            self.assertTrue(UserAccount.objects.filter(pk=self.user.pk).exists())
        response = self.client.post("/api/v1/auth/account/delete", json.dumps({"confirm": True, "password": self.password}), content_type="application/json")
        self.assertEqual(response.status_code, 401)
        self.assertEqual(response["Cache-Control"], "no-store")

    def test_wrong_password_is_bounded_and_preserves_account(self):
        for _ in range(5): self.assertEqual(self.post({"confirm": True, "password": "wrong"}).status_code, 401)
        response = self.post({"confirm": True, "password": self.password})
        self.assertEqual(response.status_code, 429)
        self.assertIn("Retry-After", response)
        self.assertTrue(UserAccount.objects.filter(pk=self.user.pk).exists())

    def test_wrong_nonce_subject_and_other_account_fail(self):
        proof = self.challenge()
        for claims in [{"nonce": "wrong"}, {"sub": "other-subject"}]:
            self.assertEqual(self.social_delete(proof, **claims).status_code, 401)
        with patch("server.auth_ownership.provider_claims") as verify:
            self.assertEqual(self.post({"confirm": True, "challenge_id": proof["challenge_id"], "id_token": "fake"}, self.other_token).status_code, 401)
            verify.assert_not_called()
        self.assertTrue(UserAccount.objects.filter(pk=self.user.pk).exists())

    def test_expiry_and_credential_revision_fail(self):
        proof = self.challenge();AuthChallenge.objects.filter(pk=proof["challenge_id"]).update(expires_at=timezone.now())
        self.assertEqual(self.social_delete(proof).status_code, 401)
        proof = self.challenge();self.user.password_hash = make_password("changed-password-123");self.user.save()
        self.assertEqual(self.social_delete(proof).status_code, 401)
        self.assertTrue(UserAccount.objects.filter(pk=self.user.pk).exists())

    def test_challenges_cannot_cross_login_link_and_close(self):
        proof = self.challenge()
        with patch("server.auth_ownership.provider_claims") as verify:
            response = self.post({"challenge_id": proof["challenge_id"], "id_token": "fake"}, path="social")
            self.assertEqual(response.status_code, 400);verify.assert_not_called()
        for action in ["LOGIN", "LINK"]:
            AuthChallenge.objects.filter(pk=proof["challenge_id"]).update(action=action)
            self.assertEqual(self.social_delete(proof).status_code, 401)

    def test_unlinked_provider_cannot_start_deletion(self):
        response = self.post({"provider": "GOOGLE", "action": "CLOSE"}, self.other_token, "social/challenge")
        self.assertEqual(response.status_code, 401)
        self.assertFalse(AuthChallenge.objects.filter(action="CLOSE", user=self.other).exists())

    def test_database_failure_rolls_back_all_erasure(self):
        with patch("server.account_deletion.TrendState.objects.filter", side_effect=DatabaseError("simulated")):
            response = self.post({"confirm": True, "password": self.password})
        self.assertEqual(response.status_code, 503)
        self.assertTrue(UserAccount.objects.filter(pk=self.user.pk).exists())
        self.assertEqual(ArticleView.objects.count(), 2)
        self.assertEqual(SavedArticle.objects.count(), 2)
        self.assertTrue(AuthSession.objects.filter(user=self.user).exists())
        self.assertEqual(self.snapshot(), self.protected)

    def test_wrong_method_and_success_replay_are_no_store(self):
        response = self.client.get("/api/v1/auth/account/delete")
        self.assertEqual(response.status_code, 405);self.assertEqual(response["Cache-Control"], "no-store")
        body = {"confirm": True, "password": self.password}
        self.assertEqual(self.post(body).status_code, 204)
        response = self.post(body)
        self.assertEqual(response.status_code, 401);self.assertEqual(response["Cache-Control"], "no-store")
