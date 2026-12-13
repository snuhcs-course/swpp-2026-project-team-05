# Recent main specification and test review — 2026-12-07

Reviewed main: `e5960c2f40f199aad156e1f566bd14a1ccbd3268`.
Scope: recent Android merges #173–#182; the approved Reader follow-ups in the
conversation determine presentation intent. No DB, API, generated analysis,
login behavior, navigation contract or release signing changes are made here.
The only production-code addition is a noninteractive classification-divider
`testTag` so its agreed boundary rule can be asserted.

## Reconciliation

| Area | Finding and correction |
| --- | --- |
| Reader #176/#177/#179/#181/#182 | Consolidated appended/superseded prose into one contract: static current reference with full source explanation; initially collapsed, equal article rows; exact per-article markers; classification-only dividers; fixed sheet height; per-article details/actions. |
| Article view hierarchy | Parent count is all distinct publishers; every child keeps its own focus and links. No child subset is promoted to a parent logo row. Stance, tone and base membership stay separate concepts. |
| Old UI tests | Replaced obsolete nested selectors, initially open detail, clickable source and neutrality-label assertions with the approved peer-row/static-reference behavior. Preserved exact destination, explanation isolation, close/re-entry and Reader position checks. |
| Top-level UI specification | Removed the obsolete three-publisher cap, paired card and numeric pager descriptions; linked the current Android contract. Web rail behavior remains separate. |
| Onboarding #175/#178/#180 | Latest main restores the two-example animated intro. Kept that reviewed behavior and its timing test; corrected stale claims that the comparison sheet repeats every A–G dock category. |
| MY/search/Home/reactions #176/#178 | Existing surface specification matches the inline analysis switch, search, Home publisher selector and reaction presentation; retained their existing test references. |
| Telemetry #173/#174 | Configuration inclusion does not prove dashboard receipt. Documented that debug disables Performance bytecode instrumentation while release keeps it; explicit hooks and live console evidence are separate. Signing setup already matches the reviewed setup. |

## Validation actually executed

Tests used an empty optional Kakao native key and a loopback backend address,
so test setup does not depend on production social authentication or article APIs.
These are test-only Gradle arguments, not product defaults.

| Check | Result |
| --- | --- |
| Focused JVM: Reader editorial model + restored onboarding | 8 tests, 0 failures/errors/skips |
| Full Android JVM suite | 297 tests across 49 suites, 0 failures/errors/skips |
| JaCoCo coverage gate | PASS: data 81.1% (goal 80%), presentation state 97.0% (goal 85%), ViewModel 89.5% (goal 60%) |
| Android lint | PASS: 0 fatal/errors, 72 warnings; warnings are not claimed resolved by this documentation/test review |
| Debug application APK | Assembled successfully; not installed on the user's phone |
| Updated Android UI test APK | Assembled successfully, including 12 Reader editorial UI cases; not executed on device |
| Test references in current editorial/tutorial/surface specs | 50 references resolved to existing methods |
| Whitespace check | `git diff --check` passed |

The first combined focused command failed during UI-test compilation because
this review's test edit omitted the explicit `assertTextEquals` import. Added
the import; the focused rerun and subsequent full check/test-APK builds passed.
This was a test-source error, not a product runtime finding.

Commands (from `android/`, with the Android Studio JDK and local SDK configured):

```sh
./gradlew -PframelessKakaoNativeKey= -PframelessBackendUrl=http://127.0.0.1:9 \
  :app:testDebugUnitTest --tests '*ReaderEditorialModelTest' --tests '*OnboardingScreenTest' \
  :app:compileDebugAndroidTestKotlin --no-configuration-cache
./gradlew -PframelessKakaoNativeKey= -PframelessBackendUrl=http://127.0.0.1:9 \
  :app:jacocoDebugUnitTestReport :app:lintDebug :app:assembleDebug \
  :app:compileDebugAndroidTestKotlin --no-configuration-cache
./gradlew -PframelessKakaoNativeKey= -PframelessBackendUrl=http://127.0.0.1:9 \
  :app:assembleDebugAndroidTest --no-configuration-cache
```

From the repository root:

```sh
python3 ci/check_coverage.py android \
  android/app/build/reports/jacoco/jacocoDebugUnitTestReport/jacocoDebugUnitTestReport.xml
```

## Remaining evidence and limits

- Updated Android UI tests are compiled/packaged, not device-executed. GitHub's
  current Android job also assembles the test APK but does not run connected tests.
  A green JVM/CI build must not be described as a device walkthrough.
- Theme fidelity, right-aligned logo geometry, large fonts, swipe boundaries and
  top-only dismissal still need dedicated device evidence. Their gaps remain
  explicit in `reader-editorial-ui.spec.md`.
- Compose views/theme coverage is 37.6% and tracking-only in the existing gate;
  this review does not lower thresholds or claim complete UI coverage.
- Lint warnings include dependency/resource modernization and existing areas
  such as Credential Manager exception handling, window sizing and gesture scope.
  No authentication or gesture defect is established solely by those warnings;
  they are not silently suppressed or changed in this review.
- No live telemetry receipt, new AI quality evaluation, backend/Web test run or
  production migration was performed. Those claims require their own evidence.
