# Android/backend release hardening — 2026-12-07

Scope: account deletion/privacy entry, existing signing-key containment, and live
DB boundary/recovery checks. Web behavior is unchanged.

## Contracts

- [Account deletion](../features/account-deletion.md) and
  [behavioral regression identifiers](account-deletion.spec.md).
- [Release signing](../features/release-signing-hardening.md) and
  [operator procedure](../../docs/release-signing.md).
- [Database configuration and backup procedure](../../docs/database-operations.md).

## Completed verification

- SQLite backend full run: 584 tests, OK, 14 platform-specific skips. No live
  publishers, provider calls or production credentials were used in that suite.
- Isolated PostgreSQL: 17 tests, OK, including owned-data deletion, rollback,
  provider-purpose isolation, direct DB permission boundaries and the
  account-view/deletion serialization regression. Repeated after the final lock
  ordering refinement; 17 tests passed again.
- `makemigrations --check --dry-run`: no model changes; no migration required.
- Missing signing configuration: debug pre-build succeeds; release validation
  fails explicitly instead of creating a releasable unsigned artifact. This is
  an intentionally failing negative check, not a passing release build.
- Preserved external keystore certificate matches the previous v24 release APK.
- Separate live read-only DB check: latest migrations, RLS enabled and no direct
  public-client grants. Private dump/isolated restore: 20 tables and 15,531 rows,
  counts identical to the exported snapshot. No production records modified.

## Android verification record

The first targeted JVM run used the locally configured Kakao key and failed
inside Kakao SDK startup under Robolectric, before feature assertions. Rerun
uses the repository's deterministic `-PframelessKakaoNativeKey=` JVM setting;
actual release builds continue using the existing key. Do not report the first
run as a product assertion failure or hide it.

Final local run: 302 JVM tests, zero failures/errors/skips; coverage gates pass
(data 81.0%, presentation state 97.0%, ViewModel 89.6%). Lint: zero errors,
72 warnings. Debug APK and instrumentation APK compiled successfully. The new
deletion UI test covers both themes, explicit consent, password and pending
controls. Compiling this test is not device execution. Compose view coverage
remains tracking-only (37.3%), with device UI execution an explicit gap.
A real account is never deleted during release verification.

## Operational limits

Removing tracked signing files does not revoke copies already in Git history.
ONE Store certificate recovery requires confirming its signing configuration;
no incompatible key rotation or history rewrite was performed. Private manual
DB backup is not scheduled backup, and excludes Storage bytes/Firebase data.
A separate least-privilege runtime DB role, scheduled recovery process and
external diagnostic retention remain operator follow-ups. These limits do not
change existing account IDs, login or public article/analysis data.
