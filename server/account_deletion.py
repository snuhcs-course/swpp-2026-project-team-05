"""Freshly authorized, atomic erasure of one app account; public news is retained."""

import hmac
from uuid import UUID

from django.contrib.auth.hashers import check_password
from django.db import transaction
from django.db.models import F, Q
from django.utils import timezone

from . import auth_ownership as ownership
from .authentication import session_from_request
from .auth_throttle import client_ip, reserve
from .models import AuthChallenge, AuthIdentity, ArticleView, TrendState, UserAccount
from .trends import viewer_key


def invalid():
    raise ownership.OwnershipError("REAUTH_REQUIRED", "본인 확인을 다시 진행해 주세요.", 401)


def erase_account(request, user, payload):
    if payload.get("confirm") is not True or set(payload) - {"confirm", "password", "challenge_id", "id_token"}:
        raise ownership.OwnershipError("VALIDATION_ERROR", "탈퇴 안내를 확인해 주세요.")
    reserve("delete_ip", client_ip(request), limit=30, window=600)
    reserve("delete_account", str(user.pk), limit=5, window=600)
    password = payload.get("password")
    has_password = "password" in payload
    has_social = "challenge_id" in payload or "id_token" in payload
    if has_password == has_social:
        raise ownership.OwnershipError("VALIDATION_ERROR", "본인 확인 방법을 하나 선택해 주세요.")
    revision = ownership.credential_revision(user)
    challenge = claims = None
    if has_password:
        if not isinstance(password, str) or not 1 <= len(password) <= 128:
            raise ownership.OwnershipError("VALIDATION_ERROR", "현재 비밀번호를 입력해 주세요.")
        if not check_password(password, user.password_hash):
            invalid()
    else:
        try:
            challenge = AuthChallenge.objects.filter(pk=UUID(str(payload.get("challenge_id"))),
                purpose="SOCIAL", action="CLOSE", user=user).first()
        except ValueError:
            challenge = None
        if not ownership.valid_challenge(challenge):
            invalid()
        if not ownership.provider_client_id(challenge.provider):
            raise ownership.OwnershipError("PROVIDER_UNAVAILABLE", "이 로그인 방법을 준비 중이에요.", 503)
        try:
            claims = ownership.provider_claims(challenge.provider, payload.get("id_token"))
        except ownership.OwnershipError as failure:
            if failure.status == 401:
                AuthChallenge.objects.filter(pk=challenge.pk, attempts__lt=5).update(attempts=F("attempts") + 1)
            raise
    with transaction.atomic():
        # Lock challenges before the account, matching linking/reset. Lock all
        # potentially cascaded challenges in PK order so password/social erasures
        # cannot invert that order while another ownership proof is in flight.
        linked_challenges = Q(user_id=user.pk)
        if user.email:
            linked_challenges |= Q(email=user.email, purpose__in=["SIGNUP", "VERIFY", "RESET"])
        list(AuthChallenge.objects.select_for_update().filter(linked_challenges).order_by("pk").values_list("pk", flat=True))
        if challenge is not None:
            challenge = ownership.locked_challenge(str(challenge.pk), "SOCIAL")
            if (not ownership.valid_challenge(challenge) or challenge.action != "CLOSE"
                    or challenge.user_id != user.pk):
                invalid()
        current = UserAccount.objects.select_for_update().filter(pk=user.pk).first()
        session = session_from_request(request)
        if current is None or session is None or session.user_id != user.pk:
            raise ownership.OwnershipError("AUTH_REQUIRED", "로그인이 만료됐어요. 다시 로그인해 주세요.", 401)
        if not hmac.compare_digest(revision, ownership.credential_revision(current)):
            invalid()
        if challenge is not None:
            if (not hmac.compare_digest(challenge.credential_hash, ownership.credential_revision(current))
                    or not hmac.compare_digest(challenge.proof_hash, ownership.proof_hash(challenge, claims["nonce"]))
                    or not AuthIdentity.objects.filter(user=current, provider=challenge.provider,
                                                       subject=claims["sub"]).exists()):
                # Keep attempt accounting on a rejected proof; no account erasure starts.
                challenge.attempts += 1
                challenge.save(update_fields=["attempts"])
                return False
        ArticleView.objects.filter(viewer_key=viewer_key(user=current, guest_id="")).delete()
        if current.email:
            AuthChallenge.objects.filter(email=current.email, purpose__in=["SIGNUP", "VERIFY", "RESET"]).delete()
        current.delete()
        TrendState.objects.filter(pk=1).update(current_snapshot=None, previous_snapshot=None,
                                             next_refresh_at=timezone.now())
    return True
