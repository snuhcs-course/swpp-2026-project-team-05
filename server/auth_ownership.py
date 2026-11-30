"""Email ownership and provider identity proofs, separate from app sessions."""

from datetime import timedelta
from functools import lru_cache
import hmac
import secrets
from uuid import UUID, uuid4

from django.conf import settings
from django.contrib.auth.hashers import is_password_usable, make_password
from django.core.mail import send_mail
from django.core.validators import validate_email
from django.core.exceptions import ValidationError
from django.db import DatabaseError, transaction
from django.utils import timezone

from .auth_throttle import client_ip, key_hash, reserve
from .models import AuthChallenge, AuthIdentity, UserAccount


class OwnershipError(Exception):
    def __init__(self, code="INVALID_PROOF", message="인증번호가 올바르지 않거나 만료됐어요. 다시 확인해 주세요.", status=400):
        self.code, self.message, self.status = code, message, status


def proof_hash(challenge, value):
    return key_hash("ownership", f"{challenge.id}:{challenge.purpose}:{challenge.email}:{value}")


def credential_revision(user):
    return key_hash("credential_revision", f"{user.pk}:{user.email}:{user.password_hash}")


def cleanup_challenges():
    try:
        with transaction.atomic():
            cutoff = timezone.now() - timedelta(days=1)
            ids = list(AuthChallenge.objects.filter(expires_at__lte=cutoff)
                       .order_by("expires_at", "pk").values_list("pk", flat=True)[:100])
            AuthChallenge.objects.filter(pk__in=ids, expires_at__lte=cutoff).delete()
    except DatabaseError:
        pass


def normalized_email(value):
    if not isinstance(value, str) or not value.strip() or len(value.strip()) > 254:
        raise OwnershipError("VALIDATION_ERROR", "올바른 이메일을 입력해 주세요.")
    value = value.strip().lower()
    try:
        validate_email(value)
    except ValidationError:
        raise OwnershipError("VALIDATION_ERROR", "올바른 이메일을 입력해 주세요.") from None
    return value


def start_email(request, email, purpose, user=None):
    if not settings.AUTH_EMAIL_ENABLED:
        raise OwnershipError("MAIL_UNAVAILABLE", "이메일 인증을 준비 중이에요. 잠시 후 다시 시도해 주세요.", 503)
    email = normalized_email(email)
    reserve("mail_ip", client_ip(request), limit=30, window=3600)
    reserve("mail_resend", email, limit=1, window=60)
    reserve("mail_email", email, limit=5, window=3600)
    target = user if purpose == "VERIFY" else UserAccount.objects.filter(email__iexact=email).first()
    code = f"{secrets.randbelow(1_000_000):06d}"
    now = timezone.now()
    challenge = AuthChallenge(id=uuid4(), purpose=purpose, email=email,
        user=target if purpose != "SIGNUP" else None,
        credential_hash=credential_revision(target) if target and purpose != "SIGNUP" else "",
        expires_at=now + timedelta(minutes=10))
    challenge.proof_hash = proof_hash(challenge, code)
    with transaction.atomic():
        AuthChallenge.objects.filter(email=email, purpose=purpose, consumed_at__isnull=True).update(consumed_at=now)
        challenge.save(force_insert=True)
    eligible = purpose != "RESET" or (target is not None and target.email_verified_at is not None)
    try:
        if eligible:
            title = {"SIGNUP": "회원가입", "RESET": "비밀번호 재설정", "VERIFY": "이메일 인증"}[purpose]
            delivered = send_mail(f"[FrameLESS] {title} 인증번호",
                f"인증번호: {code}\n\n10분 안에 입력해 주세요. 요청하지 않았다면 이 메일을 무시해 주세요.",
                settings.DEFAULT_FROM_EMAIL, [email], fail_silently=False)
            if delivered != 1:
                raise OSError("mail not accepted")
    except Exception:
        AuthChallenge.objects.filter(pk=challenge.pk).update(consumed_at=timezone.now())
        raise OwnershipError("MAIL_UNAVAILABLE", "인증메일을 보내지 못했어요. 잠시 후 다시 시도해 주세요.", 503) from None
    cleanup_challenges()
    return {"challenge_id": str(challenge.pk), "expires_at": challenge.expires_at, "retry_after": 60}


def locked_challenge(challenge_id, purpose):
    """Call within the final write transaction; failures that count return, not raise."""
    try:
        parsed = UUID(challenge_id) if isinstance(challenge_id, str) else None
    except ValueError:
        parsed = None
    if parsed is None:
        return None
    return AuthChallenge.objects.select_for_update().filter(pk=parsed, purpose=purpose).first()


def valid_challenge(challenge):
    return (challenge is not None and challenge.consumed_at is None
            and challenge.expires_at > timezone.now() and challenge.attempts < 5)


def check_email(challenge_id, code, *, purpose, email=None, user=None):
    challenge = locked_challenge(challenge_id, purpose)
    if not valid_challenge(challenge):
        return None
    if email is not None and challenge.email != email:
        return None
    if user is not None and (challenge.user_id != user.pk or challenge.email != user.email):
        return None
    matches = isinstance(code, str) and len(code) == 6 and code.isascii() and code.isdigit()
    matches = matches and hmac.compare_digest(challenge.proof_hash, proof_hash(challenge, code))
    if not matches:
        challenge.attempts += 1
        challenge.save(update_fields=["attempts"])
        return None
    return challenge


def consume(challenge):
    challenge.consumed_at = timezone.now()
    challenge.save(update_fields=["consumed_at"])


def methods_payload(user):
    return {"email": user.email, "email_verified": user.email_verified_at is not None,
            "has_password": is_password_usable(user.password_hash),
            "providers": list(user.identities.order_by("provider").values_list("provider", flat=True))}


def provider_client_id(provider):
    return {"GOOGLE": settings.AUTH_GOOGLE_CLIENT_ID, "KAKAO": settings.AUTH_KAKAO_CLIENT_ID}.get(provider, "")


@lru_cache(maxsize=2)
def jwks_client(provider):
    # Fixed URLs only. The maintained JWT library caches the public key set.
    from jwt import PyJWKClient
    url = {"GOOGLE": "https://www.googleapis.com/oauth2/v3/certs",
           "KAKAO": "https://kauth.kakao.com/.well-known/jwks.json"}[provider]
    return PyJWKClient(url, timeout=3, lifespan=300, cache_keys=False, cooldown_duration=30)


def provider_claims(provider, id_token):
    import jwt
    from jwt.exceptions import PyJWKClientConnectionError
    if not isinstance(id_token, str) or not 1 <= len(id_token) <= 7000:
        raise OwnershipError("INVALID_PROVIDER_TOKEN", "소셜 로그인 정보를 확인하지 못했어요.", 401)
    try:
        header = jwt.get_unverified_header(id_token)
        if header.get("alg") != "RS256" or not isinstance(header.get("kid"), str) or len(header["kid"]) > 200:
            raise jwt.InvalidTokenError()
        key = jwks_client(provider).get_signing_key_from_jwt(id_token)
        claims = jwt.decode(id_token, key.key, algorithms=["RS256"],
            audience=provider_client_id(provider),
            issuer=("https://accounts.google.com", "accounts.google.com") if provider == "GOOGLE" else "https://kauth.kakao.com",
            options={"require": ["exp", "iat", "iss", "aud", "sub", "nonce"], "strict_aud": True})
        if not isinstance(claims["sub"], str) or not 1 <= len(claims["sub"]) <= 255:
            raise jwt.InvalidTokenError()
        if not isinstance(claims["nonce"], str) or len(claims["nonce"]) > 200:
            raise jwt.InvalidTokenError()
        return claims
    except PyJWKClientConnectionError:
        raise OwnershipError("PROVIDER_UNAVAILABLE", "로그인 서비스에 연결하지 못했어요. 다시 시도해 주세요.", 503) from None
    except (jwt.PyJWTError, ValueError, TypeError, KeyError):
        raise OwnershipError("INVALID_PROVIDER_TOKEN", "소셜 로그인 정보를 확인하지 못했어요.", 401) from None


def social_account(challenge, claims, user=None):
    """Resolve while the single-use challenge is locked; caller commits session too."""
    identity = AuthIdentity.objects.select_related("user").filter(
        provider=challenge.provider, subject=claims["sub"]).first()
    if user is not None:
        if identity and identity.user_id != user.pk:
            raise OwnershipError("IDENTITY_CONNECTED", "이미 다른 계정에 연결된 로그인 방법이에요.", 409)
        existing = AuthIdentity.objects.filter(user=user, provider=challenge.provider).first()
        if existing and existing.subject != claims["sub"]:
            raise OwnershipError("IDENTITY_CONNECTED", "이 계정에는 이미 다른 소셜 계정이 연결돼 있어요.", 409)
    elif identity:
        return identity.user
    else:
        email = None
        if claims.get("email_verified") is True and claims.get("email"):
            email = normalized_email(claims["email"])
            if UserAccount.objects.filter(email__iexact=email).exists():
                raise OwnershipError("ACCOUNT_LINK_REQUIRED", "이미 가입된 이메일이에요. 기존 방법으로 로그인한 뒤 MY에서 연결해 주세요.", 409)
        user = UserAccount.objects.create(email=email, username=f"reader_{uuid4().hex[:20]}",
            password_hash=make_password(None), email_verified_at=timezone.now() if email else None)
    AuthIdentity.objects.get_or_create(user=user, provider=challenge.provider, subject=claims["sub"])
    return user
