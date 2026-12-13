# Verified email and social authentication tests

Intent: ownership proof must precede a new account/session or provider connection,
while existing accounts and private data keep their identity. Deterministic tests
use Django's in-memory mail backend and locally signed provider tokens, never real
mail recipients or provider credentials.

| Preconditions / action | Required postcondition |
| --- | --- |
| Valid signup code and matching form | One ordinary verified account and opaque session. Tested by: `VerifiedEmailTests.test_signup_requires_ownership` |
| No/wrong code, changed email, expired/reused challenge | No account/session; wrong attempts persist and lock after five. Tested by: `VerifiedEmailTests.test_code_binding_attempts_and_replay`, `VerifiedEmailTests.test_expired_code` |
| Repeated start/resend, shared worker limits | 60s interval, five/address/hour and IP cap; new code invalidates old. Tested by: `VerifiedEmailTests.test_resend_and_limits` |
| SMTP missing/throws | 503, no active challenge or account, no code in JSON. Tested by: `VerifiedEmailTests.test_delivery_failure_is_closed` |
| Legacy account login, then voluntary verification | Password/session/private data remain valid; only proved address gains verification. Tested by: `VerifiedEmailTests.test_legacy_login_and_verification` |
| Recovery for missing/unverified email | Indistinguishable start shape; no usable reset or credential changes. Tested by: `VerifiedEmailTests.test_reset_does_not_trust_legacy_email` |
| Valid reset vs changed credential revision/replay | Atomic password replacement + session revocation, stale code rejected. Tested by: `VerifiedEmailTests.test_reset_revokes_sessions_and_is_single_use` |
| Duplicate signup/create-session failure | No partial account or consumed successful proof after transaction rollback. Tested by: `VerifiedEmailTests.test_signup_rollback` |
| Valid Google/Kakao token with issued nonce | Ordinary account or same identity's account; only verified email retained. Tested by: `SocialAuthTests.test_provider_login_and_repeat_identity` |
| Bad signature/algorithm/issuer/audience/expiry/nonce/provider | No account/session/connection. Tested by: `SocialAuthTests.test_invalid_tokens` |
| Existing email or identity collision | No automatic merge or reassignment. Tested by: `SocialAuthTests.test_collision_and_explicit_link` |
| Linked challenge finished without its original account/session, or replayed | Rejected with no side effects. Tested by: `SocialAuthTests.test_link_binding_and_replay` |
| Provider disabled or JWKS unavailable | Safe error, ordinary login still works. Tested by: `SocialAuthTests.test_disabled_and_unavailable` |
| Browser/Android signup | Code step before account/session; input preserved on failure; secure persistence after success. Tested by: `AuthViewModelTest.signupRequiresCodeAndResendReplacesTheProofWithoutAutomaticSignup`, `AuthViewModelTest.failedMailPreservesSignupWithoutCreatingAnAccountOrBlockingLegacyLogin`, `AuthRepositoryTest.failedSecureWriteRevokesTheNewSessionAndNeverKeepsAPartialLogin`, `LoginPage.test.tsx > does not replay a registration whose response was lost`, `LoginPage.test.tsx > resends only on request, replaces the proof and preserves the destination`. |
| Android provider UI / cancellation / MY origin | Only configured buttons; cancellation preserves origin, explicit connection uses current account. Tested by: `AuthViewModelTest.legacyVerificationAndSocialLinkingKeepTheExistingSessionAndCancelQuietly`, `AuthOwnershipInstrumentedTest.providerButtonsRemainReadableInBothThemesAndLargeText`, `AuthOwnershipInstrumentedTest.legacyAccountCanVerifyAndConnectWithoutLosingItsAccount`. Tip: real provider login remains a separate device check. |
| MY identity for a signed-in social account | Do not show the guest sign-in prompt or expose a generated `reader_…` username, with or without email; retain an available email and a chosen username, and retain the guest prompt only without a session. Guest/generated-name accounts use the neutral profile icon; only chosen usernames supply an avatar initial. Tested by: `NewsScreensInstrumentedTest.profileHidesGeneratedSocialUsernameAndGuestPromptForSignedInAccount`, `NewsScreensInstrumentedTest.profilePreservesChosenUsernameAndEmail`, `NewsScreensInstrumentedTest.guestProfileRetainsSignInGuidance`. |
| Verification input / appearance | One pasteable six-digit field, preserved on failure; disabled resend during cooldown. Tested by: `AuthOwnershipInstrumentedTest.emailCodeSupportsPasteAndPreservesInputOnFailure`. |
| Android ownership HTTP transport | Email codes, passwords and provider tokens travel only in POST bodies. VERIFY/LINK use the current bearer; anonymous signup/reset/LOGIN do not inherit one. Responses preserve proof IDs, nonce, nullable email and connected providers. Tested by: `NewsApiClientTest.ownershipProofsUsePostBodiesAndAccountBoundBearerHeaders`. |
| Android ownership repository | Email verification and provider connection preserve the existing session; social login persists the returned ordinary session. Guest account operations fail before a remote request, and unavailable secure storage blocks creation of a remote social session. Tested by: `AuthRepositoryTest.ownershipOperationsRequireTheCurrentAccountAndPreserveItsSession`, `AuthRepositoryTest.socialLoginPersistsItsSessionAndUnavailableStorageRejectsBeforeNetwork`. |
| Android signup social choices | Login and signup share provider labels, ordering, enabled/loading state and retry; labels and touch targets fit light/dark and 1.5× text. Tested by: `AuthOwnershipInstrumentedTest.registrationSharesProviderActionsAndRetryAcrossThemes`. |
| Registration return path | Direct entry back exits authentication; login → signup back returns to login; code back preserves that choice. Switching to login remains within the original flow. Tested by: `AuthViewModelTest.registrationBackRespectsItsEntryAndCodeRoundTrip`. |
| Provider action on signup | Cancellation preserves the signup draft; success uses social authentication without starting email verification or treating signup as account linking. Tested by: `AuthViewModelTest.signupSocialCancellationPreservesDraftAndSuccessUsesTheSameLoginFlow`. |
| Saved, MY, onboarding and Reader guest entries | Every path exposes the same configured providers; cancellation returns to its origin and successful email signup from Saved returns to Saved. Tested by: `AuthEntryInstrumentedTest.guestEntriesShareProvidersAndReturnToTheirOrigin`, `AuthEntryInstrumentedTest.savedSignupReturnsToSavedAfterEmailVerification`. |
| Subscription authentication intent | Cancelling direct signup clears the requested follow; successful signup resumes it once. Tested by: `AuthEntryInstrumentedTest.cancelledSubscriptionDoesNotLeakIntoALaterLogin`, `AuthEntryInstrumentedTest.subscriptionSignupResumesTheRequestedFollowOnce`. |

Concurrency: use isolated PostgreSQL to prove row-lock single consumption and
unique provider ownership; SQLite tests alone do not establish race safety.
Tested by: `AuthConcurrencyTests.test_signup_code_is_consumed_once_across_workers`,
`AuthConcurrencyTests.test_provider_identity_race_cannot_create_orphan_accounts` in
the existing PostgreSQL CI job. Tip: record that job's result before release.

Live release gates: configured Gmail test delivery to an owner-authorized inbox,
Google/Kakao login and cancellation on the attached device, legacy login, Saved
and subscription return path. Never publish app passwords, codes or ID tokens.

## Local verification — 2026-11-30

- Django: 535 tests passed, with 14 PostgreSQL-only/environment skips. No live mail
  or provider call was used by the deterministic suite.
- Android: 271 JVM tests passed with no failures, errors or skips; debug/test APK
  assembly, JaCoCo report and lint passed. Existing lint warnings remain.
  The data-layer line gate passed at 1828/2264 (80.7%); no threshold changed.
- Web: 47 tests, lint and production build passed.
- Attached Galaxy S22: 20 cases passed across authentication appearance, ownership
  input and buttons, previous UI regressions, paired comparison and Reader flow.
  Provider buttons were checked at actual font scales 1.0 and 1.5 in both themes.
  The APK was installed without clearing existing app data. Screen captures were
  inspected separately from semantic assertions.
- All required CI passed on `3d05a22`, including 65 isolated PostgreSQL tests.
  The feature merged in PR #141. Production migration and configuration evidence
  is recorded in [`authentication-setup.md`](../../docs/authentication-setup.md).
  SMTP authentication and production mail-request acceptance passed; inbox
  delivery, complete signup and actual Google/Kakao device sign-in remain
  separate checks. Installation of the newly configured APK was deferred by its
  owner after the device disconnected. Earlier fixture tests do not prove those
  live flows.

## Local verification — 2026-12-01

- Unified entry: 273 Android JVM tests passed with no failures, errors or skips;
  JaCoCo gates and lint passed. JVM tests used `-PframelessKakaoNativeKey=` to
  keep provider SDK initialization out of the offline Robolectric environment.
- Configured debug and instrumentation APKs assembled successfully. The attached
  Galaxy S22 passed all 13 cases in `AuthOwnershipInstrumentedTest`,
  `AuthEntryInstrumentedTest` and `AuthAppearanceInstrumentedTest`. This includes
  actual root navigation, email-code completion with in-memory services, pending
  subscription cancellation and exactly-once resumption. No provider or mail
  service was called by these tests.
- Signup captures were inspected in light/dark at 1.0× and 1.5× text. The configured
  APK was installed with existing app data retained. Actual Google/Kakao sign-in
  and inbox delivery remain separate live checks.
- CI also compiles the instrumentation APK, so device-test source cannot silently
  become uncompilable while JVM tests and the ordinary debug APK still pass.

## MY presentation

- Starting from guest MY, login shows a back header and the email form before
  configured social providers. Registration and recovery retain that header
  style. Returning from login reaches MY. Tested by:
  `AuthEntryInstrumentedTest.myAuthKeepsSettingsHeaderAcrossSignupAndRecovery`.
- Onboarding keeps its branded login layout. Tested by:
  `AuthEntryInstrumentedTest.myAuthKeepsSettingsHeaderAcrossSignupAndRecovery`.
- Both themes and enlarged fonts retain readable provider buttons and reachable
  login, signup, and recovery controls. Tip: exercise on a narrow Android screen.
