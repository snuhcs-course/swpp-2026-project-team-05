"""Ownership preconditions for existing account API tests, never production bypasses."""
from datetime import timedelta

from django.utils import timezone

from server.auth_ownership import proof_hash
from server.models import AuthChallenge


def signup_proof(email):
    # Tests of field/password contracts begin after email ownership has been proved.
    challenge = AuthChallenge(purpose="SIGNUP", email=email.strip().lower(),
                              expires_at=timezone.now() + timedelta(minutes=10))
    challenge.proof_hash = proof_hash(challenge, "246801")
    challenge.save()
    return {"challenge_id": str(challenge.pk), "verification_code": "246801"}
