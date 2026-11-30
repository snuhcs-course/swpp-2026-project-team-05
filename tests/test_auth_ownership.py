import json
import re
from datetime import timedelta
from types import SimpleNamespace
from unittest.mock import patch

import jwt
from cryptography.hazmat.primitives.asymmetric import rsa
from django.contrib.auth.hashers import check_password, make_password
from django.core import mail
from django.db import DatabaseError
from django.test import TestCase, override_settings
from django.utils import timezone

from server.authentication import create_session
from server.models import AuthChallenge, AuthIdentity, AuthSession, AuthThrottleBucket, UserAccount


class AuthClient:
    def post(self, path, body, token=None):
        headers = {"HTTP_AUTHORIZATION": f"Bearer {token}"} if token else {}
        return self.client.post("/api/v1/auth/" + path, json.dumps(body), content_type="application/json", **headers)


@override_settings(AUTH_EMAIL_ENABLED=True, EMAIL_BACKEND="django.core.mail.backends.locmem.EmailBackend")
class VerifiedEmailTests(AuthClient, TestCase):
    password = "ownership-test-password-456"

    def start(self, email="new@example.com", purpose="SIGNUP", token=None):
        response = self.post("email/start", {"email": email, "purpose": purpose}, token)
        self.assertEqual(response.status_code, 202, response.content)
        code = re.search(r"인증번호: (\d{6})", mail.outbox[-1].body).group(1)
        return {"challenge_id": response.json()["challenge_id"], "verification_code": code}

    def signup(self, proof=None, **changes):
        return self.post("register", {"email": "new@example.com", "username": "new_reader",
            "password": self.password, "password_confirmation": self.password, **(proof or {}), **changes})

    def test_signup_requires_ownership(self):
        self.assertEqual(self.signup().status_code, 400)
        proof = self.start()
        self.assertEqual(UserAccount.objects.count(), 0)
        self.assertNotIn(proof["verification_code"], json.dumps(self.client.get("/api/v1/auth/options").json()))
        response = self.signup(proof, is_developer=True)
        self.assertEqual(response.status_code, 201)
        user = UserAccount.objects.get()
        self.assertIsNotNone(user.email_verified_at)
        self.assertFalse(user.is_developer)
        self.assertTrue(check_password(self.password, user.password_hash))
        self.assertEqual(AuthSession.objects.count(), 1)
        self.assertEqual(response["Cache-Control"], "no-store")
        self.assertNotEqual(AuthChallenge.objects.get().proof_hash, proof["verification_code"])

    def test_code_binding_attempts_and_replay(self):
        proof = self.start()
        self.assertEqual(self.signup(proof, email="other@example.com").status_code, 400)
        wrong = "000000" if proof["verification_code"] != "000000" else "111111"
        for _ in range(5):
            self.assertEqual(self.signup({**proof, "verification_code": wrong}).status_code, 400)
        self.assertEqual(AuthChallenge.objects.get().attempts, 5)
        self.assertEqual(self.signup(proof).status_code, 400)
        self.assertEqual(UserAccount.objects.count(), 0)
        AuthThrottleBucket.objects.all().delete()
        proof = self.start()
        self.assertEqual(self.signup(proof).status_code, 201)
        self.assertEqual(self.signup(proof).status_code, 400)
        self.assertEqual(AuthSession.objects.count(), 1)

    def test_expired_code(self):
        proof = self.start()
        AuthChallenge.objects.update(expires_at=timezone.now())
        self.assertEqual(self.signup(proof).status_code, 400)
        self.assertFalse(UserAccount.objects.exists())

    def test_resend_and_limits(self):
        first = self.start()
        blocked = self.post("email/start", {"email": "NEW@EXAMPLE.COM", "purpose": "SIGNUP"})
        self.assertEqual(blocked.status_code, 429)
        self.assertIn("Retry-After", blocked)
        for _ in range(4):
            AuthThrottleBucket.objects.filter(scope="mail_resend").delete()
            latest = self.start()
        self.assertEqual(self.signup(first).status_code, 400)
        AuthThrottleBucket.objects.filter(scope="mail_resend").delete()
        self.assertEqual(self.post("email/start", {"email": "new@example.com", "purpose": "SIGNUP"}).status_code, 429)
        self.assertEqual(self.signup(latest).status_code, 201)

    def test_delivery_failure_is_closed(self):
        with override_settings(AUTH_EMAIL_ENABLED=False):
            self.assertEqual(self.post("email/start", {"email": "new@example.com", "purpose": "SIGNUP"}).status_code, 503)
        with patch("server.auth_ownership.send_mail", side_effect=OSError("secret smtp diagnostic")):
            response = self.post("email/start", {"email": "new@example.com", "purpose": "SIGNUP"})
        self.assertEqual(response.status_code, 503)
        self.assertNotIn("secret smtp", response.content.decode())
        self.assertIsNotNone(AuthChallenge.objects.get().consumed_at)
        self.assertFalse(UserAccount.objects.exists())

    def test_legacy_login_and_verification(self):
        user = UserAccount.objects.create(email="legacy@example.com", username="legacy", password_hash=make_password("1234"))
        response = self.post("login", {"identifier": "legacy", "password": "1234"})
        self.assertEqual(response.status_code, 200)
        token = response.json()["token"]
        proof = self.start("ignored@example.com", "VERIFY", token)
        self.assertEqual(mail.outbox[-1].to, ["legacy@example.com"])
        self.assertEqual(self.post("email/verify", proof).status_code, 401)
        self.assertEqual(self.post("email/verify", proof, token).status_code, 200)
        user.refresh_from_db()
        self.assertIsNotNone(user.email_verified_at)
        self.assertTrue(check_password("1234", user.password_hash))
        self.assertEqual(AuthSession.objects.count(), 1)

    def test_reset_does_not_trust_legacy_email(self):
        user = UserAccount.objects.create(email="legacy@example.com", username="legacy", password_hash=make_password(self.password))
        shapes = []
        for email in ("legacy@example.com", "missing@example.com"):
            response = self.post("email/start", {"email": email, "purpose": "RESET"})
            self.assertEqual(response.status_code, 202)
            shapes.append(set(response.json()))
        self.assertEqual(shapes[0], shapes[1])
        self.assertEqual(len(mail.outbox), 0)
        self.assertTrue(check_password(self.password, user.password_hash))

    def test_reset_revokes_sessions_and_is_single_use(self):
        user = UserAccount.objects.create(email="verified@example.com", username="verified", password_hash=make_password(self.password), email_verified_at=timezone.now())
        create_session(user)
        create_session(user)
        proof = self.start(user.email, "RESET")
        body = {**proof, "password": "changed-ownership-password-456", "password_confirmation": "changed-ownership-password-456"}
        with patch("server.auth_api.AuthSession.objects.filter", side_effect=DatabaseError("rollback")):
            self.assertEqual(self.post("password/reset", body).status_code, 503)
        self.assertIsNone(AuthChallenge.objects.get().consumed_at)
        self.assertEqual(self.post("password/reset", body).status_code, 204)
        user.refresh_from_db()
        self.assertTrue(check_password(body["password"], user.password_hash))
        self.assertEqual(AuthSession.objects.count(), 0)
        self.assertEqual(self.post("password/reset", body).status_code, 400)
        AuthThrottleBucket.objects.all().delete()
        stale = self.start(user.email, "RESET")
        user.password_hash = make_password("newer-rotation-password-456")
        user.save()
        self.assertEqual(self.post("password/reset", {**body, **stale}).status_code, 400)

    def test_signup_rollback(self):
        proof = self.start()
        with patch("server.api_v1.create_session", side_effect=DatabaseError("rollback")):
            self.assertEqual(self.signup(proof).status_code, 503)
        self.assertFalse(UserAccount.objects.exists())
        self.assertIsNone(AuthChallenge.objects.get().consumed_at)
        self.assertEqual(self.signup(proof).status_code, 201)


@override_settings(AUTH_GOOGLE_CLIENT_ID="test-google-client", AUTH_KAKAO_CLIENT_ID="test-kakao-client")
class SocialAuthTests(AuthClient, TestCase):
    @classmethod
    def setUpClass(cls):
        super().setUpClass()
        cls.private_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)

    def setUp(self):
        patcher = patch("server.auth_ownership.jwks_client")
        self.jwks = patcher.start()
        self.addCleanup(patcher.stop)
        self.jwks.return_value.get_signing_key_from_jwt.return_value = SimpleNamespace(key=self.private_key.public_key())

    def challenge(self, provider="GOOGLE", action="LOGIN", token=None):
        response = self.post("social/challenge", {"provider": provider, "action": action}, token)
        self.assertEqual(response.status_code, 200, response.content)
        return response.json()

    def token(self, challenge, provider="GOOGLE", **changes):
        now = timezone.now().timestamp()
        claims = {"iss": "https://accounts.google.com" if provider == "GOOGLE" else "https://kauth.kakao.com",
            "aud": "test-google-client" if provider == "GOOGLE" else "test-kakao-client", "sub": "provider-reader",
            "iat": int(now), "exp": int(now + 600), "nonce": challenge["nonce"], **changes}
        return jwt.encode(claims, self.private_key, algorithm="RS256", headers={"kid": "fixture-key"})

    def finish(self, challenge, provider="GOOGLE", token=None, **changes):
        return self.post("social", {"challenge_id": challenge["challenge_id"], "id_token": self.token(challenge, provider, **changes)}, token)

    def test_provider_login_and_repeat_identity(self):
        for provider in ("GOOGLE", "KAKAO"):
            with self.subTest(provider=provider):
                challenge = self.challenge(provider)
                result = self.finish(challenge, provider, email=f"{provider.lower()}@example.com", email_verified=True)
                self.assertEqual(result.status_code, 200, result.content)
                user_id = result.json()["user"]["id"]
                repeat = self.finish(self.challenge(provider), provider)
                self.assertEqual(repeat.json()["user"]["id"], user_id)
        self.assertEqual(UserAccount.objects.count(), 2)
        self.assertEqual(AuthIdentity.objects.count(), 2)
        self.assertFalse(UserAccount.objects.filter(email_verified_at__isnull=True).exists())
        self.assertFalse(UserAccount.objects.filter(is_developer=True).exists())
        response = self.finish(self.challenge(), sub="unverified", email="untrusted@example.com", email_verified=False)
        self.assertIsNone(response.json()["user"]["email"])

    def test_invalid_tokens(self):
        for change in ({"iss": "https://attacker.example"}, {"aud": "wrong-app"}, {"exp": 1},
                       {"iat": int(timezone.now().timestamp()) + 1000}, {"nonce": "wrong"}, {"sub": ""}):
            self.assertGreaterEqual(self.finish(self.challenge(), **change).status_code, 400)
        challenge = self.challenge()
        for token in ("not.jwt", jwt.encode({"sub": "reader"}, "untrusted-test-signing-key-32-chars", algorithm="HS256")):
            self.assertEqual(self.post("social", {"challenge_id": challenge["challenge_id"], "id_token": token}).status_code, 401)
        bad_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
        with patch.object(self, "private_key", bad_key):
            self.assertEqual(self.finish(self.challenge()).status_code, 401)
        self.assertEqual(UserAccount.objects.count(), 0)
        self.assertEqual(AuthSession.objects.count(), 0)

    def test_collision_and_explicit_link(self):
        user = UserAccount.objects.create(email="existing@example.com", username="existing", password_hash=make_password("existing-password-456"))
        self.assertEqual(self.finish(self.challenge(), email=user.email, email_verified=True).status_code, 409)
        token, _ = create_session(user)
        linked = self.finish(self.challenge(action="LINK", token=token), token=token)
        self.assertEqual(linked.json()["providers"], ["GOOGLE"])
        login = self.finish(self.challenge())
        self.assertEqual(login.json()["user"]["id"], str(user.pk))
        other = UserAccount.objects.create(username="other", password_hash=make_password(None))
        other_token, _ = create_session(other)
        self.assertEqual(self.finish(self.challenge(action="LINK", token=other_token), token=other_token).status_code, 409)
        self.assertEqual(AuthIdentity.objects.get().user_id, user.pk)

    def test_link_binding_and_replay(self):
        user = UserAccount.objects.create(username="owner", password_hash=make_password(None))
        token, session = create_session(user)
        challenge = self.challenge(action="LINK", token=token)
        self.assertEqual(self.finish(challenge).status_code, 401)
        session.delete()
        self.assertEqual(self.finish(challenge, token=token).status_code, 401)
        token, _ = create_session(user)
        self.assertEqual(self.finish(challenge, token=token).status_code, 200)
        self.assertEqual(self.finish(challenge, token=token).status_code, 400)
        challenge = self.challenge()
        self.assertEqual(self.finish(challenge).status_code, 200)
        count = AuthSession.objects.count()
        self.assertEqual(self.finish(challenge).status_code, 400)
        self.assertEqual(AuthSession.objects.count(), count)

    def test_disabled_and_unavailable(self):
        with override_settings(AUTH_GOOGLE_CLIENT_ID=""):
            self.assertEqual(self.post("social/challenge", {"provider": "GOOGLE"}).status_code, 503)
        challenge = self.challenge()
        from jwt.exceptions import PyJWKClientConnectionError
        self.jwks.return_value.get_signing_key_from_jwt.side_effect = PyJWKClientConnectionError("private diagnostic")
        response = self.finish(challenge)
        self.assertEqual(response.status_code, 503)
        self.assertNotIn("private diagnostic", response.content.decode())
        self.assertFalse(AuthSession.objects.exists())
