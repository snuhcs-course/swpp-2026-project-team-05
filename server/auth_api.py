"""Ownership endpoints; existing password login and bearer sessions remain intact."""

from functools import wraps
from datetime import timedelta
import hmac
import secrets
from uuid import UUID

from django.conf import settings
from django.contrib.auth.hashers import make_password
from django.contrib.auth.password_validation import validate_password
from django.core.exceptions import ValidationError
from django.db import IntegrityError, transaction
from django.db.models import F
from django.http import HttpResponse, JsonResponse
from django.utils import timezone
from django.views.decorators.csrf import csrf_exempt
from django.views.decorators.http import require_GET, require_POST

from .api_v1 import _auth, _body, _error, _session_payload
from .auth_throttle import auth_errors, client_ip, reserve
from . import auth_ownership as ownership
from .models import AuthChallenge, AuthSession, AuthIdentity, UserAccount


def ownership_errors(view):
    @wraps(view)
    @auth_errors
    def guarded(request, *args, **kwargs):
        try:
            return view(request, *args, **kwargs)
        except ownership.OwnershipError as error:
            return _error(error.code, error.message, error.status)
    return guarded


def invalid_proof():
    failure = ownership.OwnershipError()
    return _error(failure.code, failure.message, failure.status)


@require_GET
def options(request):
    return JsonResponse({"email_enabled": settings.AUTH_EMAIL_ENABLED,
        "google_client_id": settings.AUTH_GOOGLE_CLIENT_ID or None,
        "kakao_native_key": settings.AUTH_KAKAO_CLIENT_ID or None})


@ownership_errors
@csrf_exempt
@require_POST
def email_start(request):
    payload, error = _body(request)
    if error:
        return error
    purpose = payload.get("purpose")
    if purpose not in ("SIGNUP", "RESET", "VERIFY"):
        return _error("VALIDATION_ERROR", "인증 요청을 확인해 주세요.", 400)
    user = None
    email = payload.get("email")
    if purpose == "VERIFY":
        user, error = _auth(request)
        if error:
            return error
        email = user.email
    result = ownership.start_email(request, email, purpose, user)
    return JsonResponse(result, status=202)


@ownership_errors
@require_GET
def methods(request):
    user, error = _auth(request)
    return error if error else JsonResponse(ownership.methods_payload(user))


@ownership_errors
@csrf_exempt
@require_POST
def email_verify(request):
    user, error = _auth(request)
    if error:
        return error
    payload, error = _body(request)
    if error:
        return error
    reserve("proof_ip", client_ip(request), limit=100, window=600)
    with transaction.atomic():
        challenge = ownership.check_email(payload.get("challenge_id"), payload.get("verification_code"),
                                          purpose="VERIFY", user=user)
        if challenge is None:
            return invalid_proof()
        current = UserAccount.objects.select_for_update().get(pk=user.pk)
        if (challenge.email != current.email or
                not hmac.compare_digest(challenge.credential_hash, ownership.credential_revision(current))):
            return invalid_proof()
        current.email_verified_at = timezone.now()
        current.save(update_fields=["email_verified_at"])
        ownership.consume(challenge)
        return JsonResponse(ownership.methods_payload(current))


@ownership_errors
@csrf_exempt
@require_POST
def password_reset(request):
    payload, error = _body(request)
    if error:
        return error
    reserve("proof_ip", client_ip(request), limit=100, window=600)
    password, confirmation = payload.get("password"), payload.get("password_confirmation")
    if (not isinstance(password, str) or not isinstance(confirmation, str)
            or len(password) > 128 or password != confirmation):
        return _error("VALIDATION_ERROR", "새 비밀번호와 비밀번호 확인을 입력해 주세요.", 400)
    try:
        validate_password(password)
    except ValidationError:
        return _error("VALIDATION_ERROR", "비밀번호는 10자 이상이며 너무 흔하거나 숫자로만 이루어지면 안 됩니다.", 400)
    with transaction.atomic():
        challenge = ownership.check_email(payload.get("challenge_id"), payload.get("verification_code"), purpose="RESET")
        if challenge is None or not challenge.user_id:
            return invalid_proof()
        user = UserAccount.objects.select_for_update().get(pk=challenge.user_id)
        if (user.email_verified_at is None or user.email != challenge.email or
                not hmac.compare_digest(challenge.credential_hash, ownership.credential_revision(user))):
            return invalid_proof()
        user.password_hash = make_password(password)
        user.save(update_fields=["password_hash", "updated_at"])
        AuthSession.objects.filter(user=user).delete()
        ownership.consume(challenge)
    return HttpResponse(status=204)


@ownership_errors
@csrf_exempt
@require_POST
def social_challenge(request):
    payload, error = _body(request)
    if error:
        return error
    provider, action = payload.get("provider"), payload.get("action", "LOGIN")
    if provider not in ("GOOGLE", "KAKAO") or action not in ("LOGIN", "LINK", "CLOSE"):
        return _error("VALIDATION_ERROR", "로그인 방법을 확인해 주세요.", 400)
    client_id = ownership.provider_client_id(provider)
    if not client_id:
        return _error("PROVIDER_UNAVAILABLE", "이 로그인 방법을 준비 중이에요.", 503)
    user = None
    if action in ("LINK", "CLOSE"):
        user, error = _auth(request)
        if error:
            return error
    if action == "CLOSE" and not AuthIdentity.objects.filter(user=user, provider=provider).exists():
        return _error("REAUTH_REQUIRED", "연결된 로그인 방법으로 본인 확인을 진행해 주세요.", 401)
    reserve("social_ip", client_ip(request), limit=50, window=600)
    nonce = secrets.token_urlsafe(32)
    challenge = AuthChallenge(purpose="SOCIAL", provider=provider, action=action, user=user,
                              expires_at=timezone.now() + timedelta(minutes=5))
    if action == "CLOSE":
        challenge.credential_hash = ownership.credential_revision(user)
    challenge.proof_hash = ownership.proof_hash(challenge, nonce)
    challenge.save(force_insert=True)
    ownership.cleanup_challenges()
    return JsonResponse({"challenge_id": str(challenge.pk), "nonce": nonce, "client_id": client_id})


@ownership_errors
@csrf_exempt
@require_POST
def social(request):
    payload, error = _body(request)
    if error:
        return error
    reserve("social_proof_ip", client_ip(request), limit=50, window=600)
    # Read before the provider call; acquire the consumption lock only afterwards.
    try:
        challenge = AuthChallenge.objects.filter(pk=UUID(str(payload.get("challenge_id"))), purpose="SOCIAL").first()
    except ValueError:
        challenge = None
    if not ownership.valid_challenge(challenge) or challenge.action not in ("LOGIN", "LINK"):
        return invalid_proof()
    if not ownership.provider_client_id(challenge.provider):
        return _error("PROVIDER_UNAVAILABLE", "이 로그인 방법을 준비 중이에요.", 503)
    try:
        claims = ownership.provider_claims(challenge.provider, payload.get("id_token"))
    except ownership.OwnershipError as failure:
        if failure.status == 401:
            AuthChallenge.objects.filter(pk=challenge.pk, attempts__lt=5).update(attempts=F("attempts") + 1)
        raise
    try:
        with transaction.atomic():
            challenge = ownership.locked_challenge(str(challenge.pk), "SOCIAL")
            if not ownership.valid_challenge(challenge):
                return invalid_proof()
            if not hmac.compare_digest(challenge.proof_hash, ownership.proof_hash(challenge, claims["nonce"])):
                challenge.attempts += 1
                challenge.save(update_fields=["attempts"])
                return invalid_proof()
            user = None
            if challenge.action == "LINK":
                user, error = _auth(request)
                if error:
                    return error
                if user.pk != challenge.user_id:
                    return invalid_proof()
                # Serialize competing provider connections and password recovery.
                user = UserAccount.objects.select_for_update().get(pk=user.pk)
                _, error = _auth(request)
                if error:
                    return error
            user = ownership.social_account(challenge, claims, user)
            result = ownership.methods_payload(user) if challenge.action == "LINK" else _session_payload(user)
            ownership.consume(challenge)
    except IntegrityError:
        # Another valid request won the identity/email unique constraint. Retry fresh.
        return _error("IDENTITY_CONFLICT", "다른 로그인 요청이 먼저 완료됐어요. 다시 시도해 주세요.", 409)
    return JsonResponse(result)


@ownership_errors
@csrf_exempt
@require_POST
def account_delete(request):
    user, error = _auth(request)
    if error:
        return error
    payload, error = _body(request)
    if error:
        return error
    from .account_deletion import erase_account
    if not erase_account(request, user, payload):
        return _error("REAUTH_REQUIRED", "본인 확인을 다시 진행해 주세요.", 401)
    return HttpResponse(status=204)
