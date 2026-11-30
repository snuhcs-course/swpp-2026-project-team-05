# Scroll-synced analysis annotation test specification

| Field | Value |
| --- | --- |
| Status | Implemented with documented gaps |
| Owner | Android Reader owner |
| Source requirements | [`../features/scroll-synced-analysis-peek.md`](../features/scroll-synced-analysis-peek.md) |
| Last reviewed | 2026-11-30 |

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
- [Unit] Haptics select the gentle segmented tick on API 34+, the text-handle
  tick on API 27–33, and stay silent on API 26.\
  Tested by: `com.swpp.team5.frameless.ui.screens.ScrollSyncedAnalysisPeekTest.annotationHapticUsesOnlyGentleSupportedConstants`
- [Integration] Haptic emission is limited to active-finding changes during a
  direct drag, with a 150 ms minimum interval; fling, programmatic movement,
  tutorial movement, and direct marker taps remain silent.\
  Tip: verify with a physical-device interaction test or manual acceptance pass.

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

- [Regression] Repeated expression taps select only and visibly acknowledge the
  tap in the dock. Content, article position and 118dp bounds remain stable; the
  comparison sheet appears only after a dock action. The feedback settles back
  to the original surface and is repeatable.\
  Tested by: `NewsScreensInstrumentedTest.repeatedMarkerTapsAcknowledgeInTheDockWithoutOpeningDetails`.

- [Component] The dock opens the existing full comparison sheet; closing it
  returns to the same populated dock, and `이 기사 읽기` still routes to the
  grounded target article.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > readerAnnotationOpensFullComparisonDetail`
- [Regression] Direct marker taps and the article-level `비교 포인트` route to
  the same finding/detail state. A manual marker remains selected until a later
  user scroll makes another scheduled marker eligible.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > readerAnnotationOpensFullComparisonDetail`,
  `com.swpp.team5.frameless.ui.screens.ReaderComparisonSummaryTest.tappingAPointOpensTheSameDetailStateAsTheDockAction`
- [Accessibility] The dock comparison action, active marker, and
  fixed-height behavior remain usable with system font scaling.\
  Tip: add large-font and merged-semantics device assertions.

## Test design

| Risk | Representative cases | Oracle |
| --- | --- | --- |
| Eligibility | centre window; edge/same-line clusters; tie | feature §4 |
| Stability | immediate change during scroll; long gap; haptic throttle | feature §4 |
| Data shape | source-only; one/two/three publishers | feature §3 |
| Layout | initial/updated dock has identical height | feature §3 |
| Navigation | dock; comparison point; target Reader | feature §5 |

## Human review checkpoint

- [x] Persistent content, fixed dock size, Android-only scope, and preservation
  of the existing comparison flow were confirmed before implementation.
- [x] Implemented assertions name executable tests; gaps remain explicit.

## Repeated-selection verification — 2026-11-30

`NewsScreensInstrumentedTest.repeatedMarkerTapsAcknowledgeInTheDockWithoutOpeningDetails`
passed on the attached Galaxy S22. It observes a repeatable surface response after
each tap, the original surface after settling, unchanged article/dock bounds and
content, and no comparison sheet until the dock is pressed. Existing scroll-sync,
comparison paging and source-only behavior passed in the same 20-case device run.
