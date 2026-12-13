# Android account deletion

Approved release-hardening scope (2026-12-07): Android and Django only; Web is
unchanged. Existing account IDs, sign-in and article analysis stay compatible.

## Intent and UI

MY → 로그인 방법 exposes a quiet `회원 탈퇴` action. Its dedicated screen
explains that the account, saved articles, subscriptions, reactions and account-
linked recent views are removed permanently; public news/analysis/images remain.
The reader confirms this statement before the final destructive action.
Cancellation returns to account settings; no account data changes on entry/back.
Use existing light/dark auth components and block duplicate/in-flight actions.

## Fresh proof and API

`POST /api/v1/auth/account/delete` requires a valid bearer session and an explicit
`confirm: true`. It accepts exactly one fresh proof:

- Local-password accounts may submit their current `password` (bounded to 128
  characters). Apply a shared per-account deletion-attempt budget and IP budget
  before password hashing; wrong passwords never mutate the account.
- Any account may reauthenticate through an already linked, configured provider.
  The existing social challenge route gains action `CLOSE` (fits the existing
  five-character field). CLOSE requires a current session, links to that account
  and credential revision, and uses the existing five-minute nonce proof.
  The delete endpoint requires matching provider subject/nonce/account/revision;
  LOGIN or LINK challenges cannot authorize deletion, and CLOSE cannot authorize
  login or connection. No provider identity is created or reassigned.

Use the same fixed JWKS/RS256/issuer/audience/expiry checks as social sign-in.
Provider cancellation is quiet. Failure preserves the session and the form.
A social-only account without an available configured linked provider shows a
clear unavailable state; it must never delete using email or bearer alone.
No mail sender, provider token or password is persisted or logged for this flow.
All responses, including errors and wrong methods, are no-store.

## Atomic erasure

Under an account row lock revalidate the bearer and current proof. Delete the
account and its cascading sessions, provider identities, mail/social challenges,
saves, follows, reactions and owned analysis-history rows in one transaction.
Delete its HMAC-derived account recent-view rows explicitly (they have no FK).
Invalidate the shared trend snapshot so deleted activity is not presented as
fresh audience data. Public articles, clusters, findings, comparisons, images,
other accounts and their activity remain untouched. Roll back all erasure on
failure. No real user is deleted during automated verification.

Return 204 only after commit. Android then clears secure session storage,
account-specific offline Saved data and personalized in-memory state, closes
authentication screens and shows signed-out MY. If the response is lost, do not
claim success; the revoked token is handled by the ordinary session-expiry flow.
Provider-side accounts and tokens in users' Google/Kakao apps are not deleted.
Firebase/backup retention and external erasure requests are described separately
in the privacy notice; this endpoint must not claim to instantly erase them.
