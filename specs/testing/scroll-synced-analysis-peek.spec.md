# Scroll-synced analysis annotation test specification

| Field | Value |
| --- | --- |
| Status | Implemented with documented gaps |
| Owner | Android Reader owner |
| Source requirements | [`../features/scroll-synced-analysis-peek.md`](../features/scroll-synced-analysis-peek.md) |
| Last reviewed | 2026-12-01 |

## Scope

Candidate selection, fixed annotation-dock layout, immediate scroll updates, direct
selection, and routing into the existing Android comparison flow.

### Non-goals

- Web behavior, analysis quality, API/database behavior, and comparison-sheet
  internals covered by their own specifications.

## Postconditions

### Candidate policy

- [Unit] Ordinary separated findings select nearest the 55% anchor, with
  reading-order ties and inclusive 10%-viewport eligibility. Long gaps retain
  the current selection. Invalid/unmeasured geometry produces no candidate.\
  Tested by: `ScrollSyncedAnalysisPeekTest.ordinaryTargetsKeepCentralSelectionAndGapRetention`.
- [Property] Top/bottom clusters, identical-line centres, and mixed TITLE/BODY
  findings have ordered targets inside the real scroll/visibility range. At each
  representable target the corresponding finding wins; reversing traversal
  reverses the sequence. No artificial text space is added.\
  Tested by: `ScrollSyncedAnalysisPeekTest.clusteredFindingsReceiveReachableOrderedTargets`,
  `ScrollSyncedAnalysisPeekTest.targetsScaleWithDensityAndStayInsideVisibilityBounds`.
- [Boundary] Very short ranges compress target spacing. Zero-scroll articles do
  not invent a scroll path; direct taps remain available. At the actual top the
  first finding wins, and at the end the last visible finding wins.\
  Tested by: `ScrollSyncedAnalysisPeekTest.shortAndNonScrollableArticlesHaveExplicitBoundaryBehavior`.
- [Regression] Manual selection survives idle layout and is replaced only after
  another real user scroll; initial/restored/programmatic movements do not arm
  selection. The fixed dock stays the same height and returns to the first
  finding on a complete upward scroll.\
  Tested by: `NewsScreensInstrumentedTest.readerKeepsFixedAnnotationDockAndUpdatesItDuringUserScroll`.
- [Unit] The platform boundary supports feedback on API 27+ and stays silent on
  API 26 or when the app preference is off.\
  Tested by: `ScrollSyncedAnalysisPeekTest.annotationHapticRespectsPreferenceAndSupportedTick`.
- [Unit] A supported native CLICK has scale 0.70, no delay and TOUCH usage with
  no bypass flags. A disabled system touch-feedback switch emits neither a
  composed effect nor a fallback. Unsupported primitives fall back once to the
  standard system click.\
  Tested by: `ReaderHapticsTest.nativeClickUsesModeratedScaleWithoutBypassingTouchSettings`,
  `ReaderHapticsTest.disabledSystemTouchFeedbackEmitsNothing`,
  `ReaderHapticsTest.unsupportedNativeClickFallsBackOnceToTheSystemClick`.
- [Persistence] Scroll vibration defaults to on; both off and on survive a new
  repository/ViewModel instance, including guest and account-state changes.\
  Tested by: `NewsRepositoryTest.scrollHapticsPreferenceSurvivesRepositoryRecreation`,
  `NewsViewModelTest.scrollHapticsPreferenceSurvivesNavigationViewerChangesAndRecreation`.
- [Component] MY News settings exposes one labeled switch whose whole row is
  operable, reflects the current value, and does not change analysis selection.\
  Tested by: `AuthEntryInstrumentedTest.scrollHapticsSwitchWorksForGuestsAndTracksPreference`.
- [Unit] Each distinct automatic selection applies the finding before emitting
  exactly one enabled haptic. Back-to-back changes have no time limit or queue;
  null/unchanged candidates, initial selection and preference-off stay silent.\
  Tested by: `ScrollSyncedAnalysisPeekTest.automaticSelectionAndFeedbackAreOneImmediateTransition`.
- [Integration] Automatic transitions after finger release, including the final
  settling frame, request feedback through the same path as direct dragging.
  Programmatic/tutorial movement and direct marker taps remain silent. Clearing
  the user-scroll flag cannot discard the final selected candidate.\
  Tested by: `NewsScreensInstrumentedTest.readerFlingSelectionEmitsHapticsAfterRelease`.
- [Integration] Turning vibration off does not stop automatic selection during a
  fling and produces no feedback requests.\
  Tested by: `NewsScreensInstrumentedTest.readerFlingKeepsSelectionWorkingWithVibrationOff`.

### Fixed presentation

- [Component] An analyzed article starts with one populated dock, keeps its
  height after deliberate scrolling, and eventually changes to the new scheduled
  finding without creating a second dock.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > readerKeepsFixedAnnotationDockAndUpdatesItDuringUserScroll`
- [Unit] Comparison count is publisher-diverse; source-only data produces no
  comparison row or count.\
  Tested by: `com.swpp.team5.frameless.ui.screens.ScrollSyncedAnalysisPeekTest.peekContentKeepsTwoPublisherDiverseExactMarkersAndCountsTheRest`,
  `com.swpp.team5.frameless.ui.screens.ScrollSyncedAnalysisPeekTest.sourceOnlyPeekHasNoComparisonRows`
- [Component] A source-only finding remains in the dock without exposing or
  opening an empty comparison surface.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > sourceOnlyFindingStaysInDockWithoutDetailAction`

### Navigation and regression

- [Regression] Tapping either a current or another title/body marker opens that
  exact finding's existing comparison sheet immediately. Closing preserves the
  dock selection and source geometry; tapping again opens the same finding.\
  Tested by: `NewsScreensInstrumentedTest.expressionTapsOpenExactComparisonRegardlessOfCurrentSelection`.
- [Boundary] Repeated source-only taps keep the dock feedback and never open an
  empty sheet. Plain text and disabled analysis do not expose invisible targets.\
  Tested by: `NewsScreensInstrumentedTest.sourceOnlyMarkerTapsAcknowledgeWithoutOpeningDetails`,
  `NewsScreensInstrumentedTest.plainTextAndDisabledAnalysisDoNotOpenComparisons`.
- [Regression] Scrolling changes only the active highlight/dock, never opens a
  comparison sheet, and keeps the existing reachable-target and haptic policy.\
  Tested by: `NewsScreensInstrumentedTest.readerKeepsFixedAnnotationDockAndUpdatesItDuringUserScroll`,
  `ScrollSyncedAnalysisPeekTest.clusteredFindingsReceiveReachableOrderedTargets`.

- [Component] The dock opens the existing full comparison sheet; closing it
  returns to the same populated dock, and `이 기사 읽기` still routes to the
  grounded target article.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > readerAnnotationOpensFullComparisonDetail`
- [Regression] Direct marker taps and the dock open the same existing
  detail sheet when comparison evidence exists. The former top comparison preview is absent. A manual marker
  remains selected until a later user scroll makes another marker eligible.\
  Tested by: `NewsScreensInstrumentedTest.readerAnnotationOpensFullComparisonDetail`,
  `NewsScreensInstrumentedTest.readerDockKeepsComparisonNavigationWithoutTopPoints`
- [Accessibility] The dock comparison action, active marker, and
  fixed-height behavior remain usable with system font scaling.\
  Tip: add large-font and merged-semantics device assertions.

## Test design

| Risk | Representative cases | Oracle |
| --- | --- | --- |
| Eligibility | centre window; edge/same-line clusters; tie | feature §4 |
| Stability | immediate change during scroll; long gap; rapid haptic transitions | feature §4 |
| Data shape | source-only; one/two/three publishers | feature §3 |
| Layout | initial/updated dock has identical height | feature §3 |
| Navigation | marker; dock; target Reader | feature §5 |

## Human review checkpoint

- [x] Persistent content, fixed dock size, Android-only scope, and preservation
  of the existing comparison flow were confirmed before implementation.
- [x] Implemented assertions name executable tests; gaps remain explicit.

## Historical repeated-selection verification — 2026-11-30

The selection-only behavior below was superseded on 2026-12-01 for
comparison-backed markers. Source-only feedback remains unchanged.

`NewsScreensInstrumentedTest.repeatedMarkerTapsAcknowledgeInTheDockWithoutOpeningDetails`
passed on the attached Galaxy S22. It observes a repeatable surface response after
each tap, the original surface after settling, unchanged article/dock bounds and
content, and no comparison sheet until the dock is pressed. Existing scroll-sync,
comparison paging and source-only behavior passed in the same 20-case device run.

## Direct comparison tap verification — 2026-12-01

Twelve Reader regressions passed on the connected Galaxy S22. They cover current
and other TITLE/BODY expression taps, repeated opening after dismissal,
source-only feedback, plain-text and analysis-off boundaries, the tutorial's
direct and guided paths, and the existing comparison/target-article flow.
The scroll test traverses down and back to the first finding while asserting
that automatic selection never opens a sheet. The scroll candidate and haptic
implementation is unchanged.

## Vibration preference verification — 2026-12-04

Android JVM tests passed 276/276 with the same empty Kakao-key configuration as
CI (`-PframelessKakaoNativeKey=`); a configured local Kakao SDK otherwise fails
before Robolectric tests can start because the host has no signing certificate.
The data, presentation-state and ViewModel coverage gates passed. Debug lint
reported no errors, and both the application and instrumentation APKs built.

On the connected Galaxy S22, the guest MY switch regression and the existing
scroll-down/back-to-first-finding regression passed (2/2). The installed app's
device preference also retained off after force-stop and relaunch. These checks
cover setting state and selection behavior; physical perceived intensity and
sub-150ms motor responses remain a manual device acceptance check.

## Fling synchronization and moderated click verification — 2026-12-04

The user requested feedback during fling inertia and a slightly reduced strength.
The implementation now processes automatic selection and its feedback together,
then disarms at rest after the final position. Supported devices use one native
CLICK at 0.70 scale rather than the previous Samsung system-click pattern.

The final Android JVM run passed 280/280 with all enforced coverage gates;
debug lint and both APK builds passed. An earlier full run failed to extract
Robolectric fonts because the disk was full; after space became available the
complete suite passed without excluding tests.

Six instrumented cases passed on the connected Galaxy S22: fling feedback after
release, selection with vibration off, the existing scroll/down-to-top case,
the MY preference switch, and two outlet-button feedback cases. Device vibration
records independently confirmed TOUCH-use native CLICK at 0.70 with zero added
delay and no bypass flags. Subjective intensity still depends on the device.
