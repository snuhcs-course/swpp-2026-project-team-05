# Authentication setup

The behavior and API contract are in
[`verified-social-auth.md`](../specs/features/verified-social-auth.md). This page
records deployment configuration, not a claim that live authentication passed.

## Google

The `FrameLESS Auth` Google Cloud project is `frameless-team05-auth`, owned by
`frameless.team05@gmail.com`. No billing account or paid trial was enabled.

- Server audience: `634661057023-n1g7ckdom2uj532ula2nke77qofon5ve.apps.googleusercontent.com`
- Android debug client: `634661057023-sfck0q9fougtnp0v66s25glffji1rt2m.apps.googleusercontent.com`
- Android package: `com.swpp.team5.frameless`
- Debug certificate SHA-1: `F6:46:95:F3:21:6A:EB:A0:F1:CF:9D:68:BD:35:5D:76:92:32:D9:12`

Set `FRAMELESS_GOOGLE_CLIENT_ID` to the **server audience**, not the Android ID.
The app reads that public audience from `/api/v1/auth/options`. Backend ID-token
verification does not use the Web client's generated secret. Keep that unused
secret out of the app and repository.

On 2026-11-30 the consent screen remained in Testing. The sender account and
`kimsm34@snu.ac.kr` were registered as test users. Google documents an exception
for basic Sign in with Google (`openid`, email and profile only): these requests
do not require allowlisting or the usual seven-day test authorization lifetime.
This integration requests only basic identity; it does not request Gmail access.
Workspace/account restrictions can still apply. Verify real device sign-in before
release, and review console branding/publication for wider distribution. See
[Google's audience rules](https://support.google.com/cloud/answer/15549945?hl=en).
A release APK needs its actual signing certificate registered separately from
the current debug certificate.

## Gmail verification mail

Set `FRAMELESS_EMAIL_USER=frameless.team05@gmail.com` and store its app password
as the secret `FRAMELESS_EMAIL_PASSWORD`. Use Gmail SMTP, port 587 with STARTTLS.
The Google account's ordinary password is not an SMTP app password.

The account owner must enable two-step verification and complete credential
enrollment themselves, then generate an app password. Do not put either password
in chat, Git, build properties or a setup report. Until the app password is
configured, email ownership endpoints return a retryable unavailable error.
Existing password login still works.

## Kakao

The [FrameLESS app in Kakao Developers](https://developers.kakao.com/console/app/1673208)
has app ID `1673208`. Kakao Login and OpenID Connect are enabled. Its native key
has the Android package above and debug key hash `9kaV8yFq66Dxz51ovTVddpIy2RI=`
registered. Configure the same native app key in both places:

- Backend: `FRAMELESS_KAKAO_NATIVE_KEY`
- Android local/Gradle property: `framelessKakaoNativeKey`

Rebuild the APK after changing the Android key. Its key must match the server's
public option before the Kakao button appears. Never reuse a Google password for
Kakao. The SDK redirect scheme is generated from the native key.

## Release order and checks

1. Pass deterministic suites and the isolated PostgreSQL concurrency/RLS job.
2. Configure SMTP and provider settings. Verify ownership of these configurations
   before exposing the new signup flow.
3. Apply additive migration `0020_verified_social_auth` before deploying backend
   code that reads `email_verified_at`. It does not rewrite existing accounts or
   article/analysis records. A code rollback may keep these additive columns and
   tables; do not reverse the migration after real identities have been linked.
4. Deploy backend, then matching Web and Android clients. Older clients can still
   log in, but their old direct signup request cannot satisfy required email proof.
5. Verify real mail delivery, new signup, legacy login, Google/Kakao login,
   cancellation, explicit account connection and return to Saved/subscriptions on
   the attached phone. Record outcomes without codes, passwords or ID tokens.

## Deployment evidence — 2026-11-30

- [PR #141](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/141)
  merged as `4d66a9e` after all required CI and preview deployment checks passed
  on `3d05a22`. The isolated PostgreSQL job passed 65 tests.
- Migration `0020_verified_social_auth` was applied before backend deployment.
  Existing account, session, Saved, subscription and reaction rows were compared
  before and after and remained unchanged. Legacy email addresses were not
  backfilled as verified; the new ownership tables have RLS enabled.
- Production has the Google audience, sender address and SMTP app-password
  secret configured. Gmail STARTTLS authentication passed. The production
  `/auth/options` reports email availability and the configured Google audience;
  `/auth/email/start` accepted an owner-authorized verification-mail request with
  HTTP 202 and returned no verification code. This records SMTP/API acceptance,
  not independent confirmation of inbox delivery or successful signup.
- Kakao app creation, Login/OIDC activation and Android package/key-hash
  registration were saved in its console. The matching native key is configured
  in Vercel Production and ignored Android local properties. The configured
  debug APK assembled successfully.
- The newly configured APK has not been installed: the device was disconnected,
  and its owner deferred phone installation. Real Google/Kakao login,
  cancellation, explicit linking and the remaining device checks are still open.
  Earlier fixture-based device tests do not establish provider login success.
