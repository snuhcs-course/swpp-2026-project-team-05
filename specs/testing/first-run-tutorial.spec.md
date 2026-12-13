# First-run tutorial test specification

| Field | Value |
| --- | --- |
| Status | Implemented with documented gaps |
| Owner | Reader / onboarding feature owner |
| Source requirements | [`../features/first-run-tutorial.md`](../features/first-run-tutorial.md) |
| Last reviewed | 2026-12-07 |

## Scope

Android first-launch onboarding, the first-analyzed-article coach marks, and
selected-expression/explanation continuity (A–G dock labels and sentence-group
stances are distinct metadata). The removed question-mark action is not a replay entry.

### Non-goals

- A screenshot/pixel-perfect visual baseline; Web. Marker-to-spotlight geometry
  and hit targeting remain part of the Reader correctness contract.

## Preconditions

- A fresh installation has no `frameless_tutorial` preferences.
- Coach-mark tests need an article with at least one finding with comparisons,
  one with a finding without comparisons, and one with no findings.

## Postconditions

### Success

- [Unit] A fresh install shows onboarding; finishing it persists and a new
  instance does not show it.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.freshInstallShowsIntroAndFinishingItPersists`
- [Unit] With comparisons, the coach advances TAP_FINDING → ANNOTATION_DOCK →
  COMPARISON and persists only when finished.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.fullReaderCoachWithComparisonsAdvancesThroughThreeStepsAndPersists`
- [Unit] Replaying onboarding re-arms the reader coach for the next article
  with findings.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.replayShowsIntroAgainAndRearmsTheReaderCoach`
- [Component] The replay/help action appears in the all-topics `전체 뉴스` section
  until the Reader coach is completed or skipped, and MY always retains replay.
  It is absent from `언론사`, `정치`, `사회`, and `경제`.\
  Tested by: `com.swpp.team5.frameless.ui.screens.AlphaFeedbackInstrumentedTest.newsGuideDisappearsWhenReaderTutorialCompletes`,
  `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.readerGuideFollowsCoachCompletionPersistenceAndExplicitReplay`.
  Tip: retain manual app-shell checks for the MY origin and category exclusions.
- [Acceptance] The intro presents two highlighted examples, the introduction,
  and `시작하기` with a trailing right-arrow icon on a single screen. The main
  action is reachable at large font sizes. A signed-in replay hides `로그인하러 가기`.\
  Tested by: `OnboardingScreenTest.comparisonHoldsThenMovesUpWithItsNoteBeforeActionsAppear`.\
  Tip: check the normal and large font layouts in both appearance modes.
- [Component] Opening the intro reveals `조세일보`, then `경기일보`, then
  a short comparison note between them, with equal pauses after the cards.
  The group holds its position for about one and a half seconds, then moves up
  together and stays visible. The introduction appears beneath it, followed
  by footer actions.\
  Tested by: `com.swpp.team5.frameless.ui.screens.OnboardingScreenTest.comparisonHoldsThenMovesUpWithItsNoteBeforeActionsAppear`
- [Acceptance] With system animations disabled, the final state is visible
  immediately and footer actions are reachable.\
  Tip: check the final state with the animator duration scale off.
- [Unit] The label guide examples list A–G once, each with a real chip label.\
  Tested by: `com.swpp.team5.frameless.ui.screens.ExpressionLabelGuideTest.guideListsEveryRubricCategoryOnceWithTheChipLabel`
- [Component] A spotlighted comparison-backed phrase opens the comparison
  sheet directly and advances the coach to its comparison callout, without a
  hidden dock overlay. `하단 설명 보기` still follows the guided dock step.\
  Tested by: `NewsScreensInstrumentedTest.coachExpressionTapAdvancesToTheVisibleComparisonStep`.
  Tip: retain a manual pass of the guided button path in addition to coordinator tests.
- [Acceptance] `로그인하러 가기` on the intro opens the login screen and
  onboarding does not reappear after closing it.\
  Tip: add an instrumented test around `FrameLESSApp` with fake view models.

### Errors and boundaries

- [Component] A wrapped marker exposes only its per-line expression fragments,
  not unrelated title/body text inside their enclosing rectangle. Every exposed
  fragment selects the same finding. Body targets remain aligned after image
  layout and automatic tutorial scrolling.\
  Tested by: `com.swpp.team5.frameless.ui.components.ReaderCoachTargetTest.wrappedTitleSpotlightRejectsUnmarkedWordsInsideItsEnclosingRectangle`,
  `com.swpp.team5.frameless.ui.components.ReaderCoachTargetTest.bodyCoachAfterPhotoAndCaptionUsesTheVisibleMarkerCoordinates`.
- [Unit] A finding without comparisons ends the coach at step 2.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.findingWithoutComparisonsEndsCoachAtAnnotationDock`
- [Unit] The coach does not start before onboarding is finished.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.readerCoachWaitsUntilIntroIsFinished`
- [Unit] Out-of-order events do not skip steps.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.outOfOrderEventsDoNotSkipSteps`
- [Unit] Closing a comparison sheet when no coach is active does not consume
  the coach.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.dismissingWithoutAnActiveCoachDoesNotMarkItSeen`
- [Unit] The tooltip is placed below a spotlight in the upper half and above
  it otherwise.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.tooltipSitsBelowSpotlightInUpperHalfAndAboveInLowerHalf`
- [Unit] A temporarily stale spotlight coordinate is clamped before it becomes
  Compose padding, so first Reader entry cannot crash during relayout.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.tooltipPaddingNeverPassesNegativeCoordinatesToCompose`
- [Acceptance] An article with no findings, or opened from a comparison sheet,
  does not start the coach.\
  Tip: instrumented test asserting `onEligible` is never called for these readers.
- [Integration] No scroll-synced automatic dock replacement occurs while a coach
  step is active, and tutorial movement emits no annotation haptic; the
  spotlighted marker remains the coached selection route.\
  Tip: cover the coach-active suppression state in the scroll-synced dock
  Reader integration test.

### State transitions

- [Acceptance] The primary action, skip, and system Back dismiss the intro
  and land at its origin, including MY for a settings replay.\
  Tip: add an `OnboardingScreen`/`FrameLESSApp` navigation test; this behavior
  is not established by the Reader coach's separate Back cases.

- [Unit] Skipping at step 1 is persisted and the coach never restarts.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.skippingAtFirstStepIsRememberedAndCoachDoesNotRestart`
- [Acceptance] System Back during steps 1–2 ends the coach and leaves the
  reader open.\
  Tip: instrumented `Espresso.pressBack()` test.

## Undefined behavior

- Rotation mid-coach may restart the current article's coach from the step
  held in the view model; spotlight position is recomputed on layout.

## Test design

| Risk or partition | Representative cases | Oracle source |
| --- | --- | --- |
| Happy path | onboarding finish; full 3-step coach | feature §2–3 |
| Boundary | finding without comparisons; no findings | feature §3 |
| Error | events out of order; dismiss without coach | feature §3 |
| State interaction | skip persisted; onboarding before coach | feature §3, §5 |

## Human review checkpoint

- [x] Product intent and non-goals were reviewed (see feature §0).
- [x] Assertions come from the specification, not the implementation output.
- [x] Missing coverage is recorded as `Tip`, not hidden.
- [x] The implemented annotation-dock transition is reflected in the contract.
