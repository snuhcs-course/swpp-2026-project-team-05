# Verified email and social sign-in

## Scope and compatibility

Approved direction: require email ownership for accounts created by email from
this rollout onward. Existing accounts, passwords, sessions, Saved articles,
subscriptions and reactions retain their IDs and continue to work. Existing
accounts may verify their address voluntarily. Do not mark legacy addresses as
verified without proof. This feature does not implement the deferred browser
cookie migration in `account-security.md`.

Android supports Google through Credential Manager and Kakao through its official
Android SDK with OpenID Connect. Both exchange a provider ID token for the existing
opaque FrameLESS session. Web retains its email login and gains the same email
verification and recovery flow. Merged Web parity adds Google browser sign-in
with the same nonce-bound exchange; Kakao native buttons remain Android-only. No Firebase/Supabase Auth migration or additional session-token format.

## Email ownership and recovery

- Sender: `FrameLESS <frameless.team05@gmail.com>`, using Django SMTP with Gmail
  STARTTLS on port 587. Credentials live only in server environment variables.
  The sender is the dedicated Gmail account created for this service. Enable
  two-step verification and supply its app password before live enablement.
  No password, code, ID token or complete mail content is logged or committed.
- Signup collects the existing email, username and password fields. It sends a
  six-digit code, then submits those fields with the challenge ID and code. Only
  that final successful transaction creates the account and session. Passwords
  and codes stay in client memory, never preferences, browser storage or URLs.
- Codes expire after 10 minutes and allow at most five wrong attempts. Codes are
  stored as keyed digests, bound to an unpredictable challenge ID, exact normalized
  email, purpose and, where applicable, account and credential revision. They are
  single-use. Resending invalidates prior codes for that email/purpose.
- Enforce a 60-second resend interval, five sends per address/hour and 30 per
  IP/hour using the existing shared database limiter. Verification also has an
  IP budget. Cleanup is opportunistic and bounded, without a new worker service.
- Start responses do not reveal whether an address exists. Recovery sends a
  usable code only for an existing address previously verified by email or a
  trusted provider. A legacy unverified address cannot reset someone else's
  account: its owner must first sign in with the existing password and verify it.
- Password recovery validates the same password policy as signup, consumes the
  code, changes the password and revokes all sessions in one transaction. A code
  issued before a password change cannot change it again. Return to sign-in after
  recovery; do not automatically create another session.
- A failed send returns a retryable error and leaves no usable challenge. Missing
  SMTP configuration fails closed for new email registration/recovery, without
  preventing ordinary login or public browsing. No console-mail production fallback.

## Provider identities

- Identify users by unique `(provider, subject)`, never a nickname or email. One
  identity per provider per FrameLESS account. Store no provider access/refresh
  token. New social users have an unusable local password and ordinary privileges.
- Before SDK login, issue a five-minute, single-use nonce challenge. Bind it to
  provider, login/link action and current account for linking. Validate the ID
  token signature with fixed provider JWKS URLs, RS256 only, configured audience,
  issuer, expiry, issued-at and nonce. Use maintained JWT verification with short
  network timeouts and bounded public-key caching. Never trust a client-supplied
  subject/email, unverified JWT payload or caller-selected key URL.
- A verified provider email may initialize a new account's verified address.
  Missing/unverified email is stored as null. If the email already belongs to an
  account, ask the person to sign in using its existing method and explicitly
  connect the provider. Never silently merge accounts or transfer their data.
- Connection requires a currently valid session at both challenge creation and
  completion. The nonce cannot be repurposed for another account/provider/action.
  A provider identity already connected elsewhere cannot be reassigned. Repeated
  successful login resolves to the same account; replay cannot issue a session.
- Configured providers appear on Android's login screen and in MY's sign-in
  methods page. Cancellation is quiet, duplicate taps are blocked, and errors
  stay in the originating flow. Disabled/unconfigured providers are hidden.

## Storage and API

Add nullable `UserAccount.email_verified_at`, `AuthIdentity` and one expiring
`AuthChallenge` table for email and provider nonces. Keep backend-only database
permissions/RLS. Do not alter article or analysis tables.

All `/api/v1/auth/*` responses are `no-store`. JSON endpoints use the existing
body-size limit, error envelope, rate-limit Retry-After and bearer transport.

| Endpoint | Contract |
| --- | --- |
| GET `/options` | Public provider enablement/client IDs and mail availability |
| POST `/email/start` | email + purpose SIGNUP/RESET; VERIFY requires bearer and uses its account email; returns challenge_id, expires_at, retry_after |
| POST `/register` | Existing fields + challenge_id + verification_code; verified account/session only on success |
| POST `/email/verify` | Current bearer + challenge_id/code; verifies that account's unchanged address |
| POST `/password/reset` | challenge_id/code + password/confirmation; revokes sessions, returns 204 |
| GET `/methods` | Bearer; email, verified flag, password availability, connected providers |
| POST `/social/challenge` | provider GOOGLE/KAKAO, action LOGIN/LINK; returns challenge_id, nonce, client_id; LINK requires bearer |
| POST `/social` | challenge_id + id_token; LOGIN returns session, LINK requires original bearer and returns methods |

## Client flow and rollout

Email form → verification code → original Saved/subscription/reading destination.
Android login and registration expose the same configured Google/Kakao actions,
ordering, appearance, loading state and provider retry. These actions use the
same social identity flow: an existing identity signs in, and a new identity may
create an account without requiring an email-form draft or email challenge.
Both actions say “continue” so their meaning is valid on either screen.

All entry points (MY, Saved, article save/reaction, subscriptions and onboarding)
use this shared flow. Registration opened from login returns to login on back;
registration opened directly from a guest entry returns to that entry. A separate
“already have an account” action switches to login without losing the original
Saved/subscription intent. Cancelling the whole flow clears that pending intent;
successful authentication preserves the existing destination and applies a
requested subscription once. Email-code back returns to the draft before leaving
the authentication flow. Back/switch/provider actions are disabled while a request
is in flight, and provider cancellation preserves the current pane and form.

Back permits correction without persisting secrets. Resend honors server cooldown;
wrong/expired codes preserve form input. MY offers verification for legacy accounts
and explicit provider connection. Login has password recovery. Light/dark mode,
scrolling with keyboard, 48dp targets and existing origin navigation are retained.

Deploy schema and compatible backend before the corresponding clients. Configure
SMTP and developer-console clients before enabling new methods. Until then, no
claim that real mail or social sign-in has passed live testing. App passwords and
provider-console ownership/consent steps require the account owner's interaction.

References: [Google Credential Manager](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation),
[Google server verification](https://developers.google.com/identity/sign-in/android/backend-auth),
[Kakao OIDC](https://developers.kakao.com/docs/ko/kakaologin/utilize),
[Gmail app passwords](https://support.google.com/mail/answer/185833?hl=ko),
[OWASP recovery](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html).

## MY authentication presentation

The guest account action in MY opens a compact, settings-style login page. Use
the same back header through registration, email code entry, and password
recovery. Put email form fields and their primary action first, with the
configured provider buttons and their branding below. The onboarding entry keeps
the branded presentation. Authentication, validation, and back destinations
follow the same rules described above.
