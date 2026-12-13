# Alpha feedback: Android reading and navigation polish

Scope: the eight UI improvements approved on 2026-11-30. Preserve search scope,
article ordering, analysis data, category definitions, authentication, and the
existing tap → dock → comparison → article navigation. No Web or database change.

## Preconditions

Use deterministic articles and publishers, light/dark appearance, a completed
and incomplete reader tutorial, and findings with multiple categories. Exercise
the guest authentication sheet at normal and enlarged system font sizes.

## Postconditions

- Login and registration each have at least 48dp of actual button height;
  spacing is outside the buttons and their labels are not vertically clipped.
  Both actions retain their original callbacks.
  The label oracle checks vertical overflow, complete single-line text, absence
  of ellipsis and containment within the button. Width measurement allows only
  one physical pixel for fractional paragraph-to-integer layout rounding.
  Tested by: `com.swpp.team5.frameless.ui.screens.AlphaFeedbackInstrumentedTest.guestAuthActionsKeepFullHeightAndReadableLabels`.
- The News reading guide is available until the reader coach is completed or
  skipped. Completion survives a new view-model instance; an explicit MY replay
  re-arms it. MY replay and its return destination remain available.
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.TutorialViewModelTest.readerGuideFollowsCoachCompletionPersistenceAndExplicitReplay`,
  `com.swpp.team5.frameless.ui.screens.AlphaFeedbackInstrumentedTest.newsGuideDisappearsWhenReaderTutorialCompletes`.
- Pressing a marked expression gives temporary background feedback, including
  repeated presses on the same selection. Release preserves the finding callback;
  scrolling cancels the press without opening anything or leaving a pressed mark.
  Tested by: `com.swpp.team5.frameless.ui.screens.AlphaFeedbackInstrumentedTest.highlightPressFeedbackReleasesAndCancelsWithoutChangingTheText`.
- The current reference preserves the selected expression, source publisher
  and dock explanation. Current editorial classifications remain separate from
  the dock's A–G labels, superseding the earlier repeated-category panel.
  Tested by: `ReaderEditorialInstrumentedTest.currentArticleAppearsOnceWithoutNeutralityVerdict`,
  `ReaderEditorialInstrumentedTest.sourceReferenceStaysStaticAndUncoveredRowsRemainReadable`.
- Text-only discovery rows have separators between consecutive rows, with none
  after the final row. Search, Saved, publisher article lists and settings follow
  the same between-items rule, including filtered lists and pagination.
  Tested by: `com.swpp.team5.frameless.ui.screens.AlphaFeedbackInstrumentedTest.discoverySeparatorsStayBetweenRowsAsTheListChanges`.
  Tip: verify the other list surfaces on device; page additions must retain keys,
  tap targets and scroll position.
- News, Saved and MY root headings use the same 25sp extra-bold hierarchy.
  Home search, article search and publisher search share a neutral inset surface,
  14dp corners and at least 48dp height. Search semantics and query handling stay
  intact in both themes.
  Tip: inspect actual text metrics and device captures in light and dark modes.
- Onboarding and coach copy explain automatic scroll selection first, optional
  direct phrase selection second, and tapping the dock for comparison details.
  The guide does not imply a phrase tap opens a new page or requires repeated taps.
  Tip: replay the restored single-screen, two-example intro and three-step
  Reader coach on device; the old three-page intro is superseded.

## Failure and state boundaries

An article without findings does not consume the coach. During coaching, existing
spotlight hit geometry and automatic-selection suppression remain unchanged.
No comparisons means no dead comparison action. Category or publisher text must
wrap or ellipsize without displacing the sheet close action. The old question-mark
label-guide entry remains removed.

## Local verification — 2026-11-30

The affected Android build, debug/test APK assembly, JaCoCo report and lint tasks
passed. The full JVM suite ran 264 tests with no failures, errors or skips.
Eighteen device cases passed on the connected Galaxy S22, including these four
new regressions, paired comparison paging, existing scroll-synced selection,
search filters/empty results, subscription search and authentication appearance.
The auth content case was also rerun after aligning its background with the real
sheet. It asserts the requested font scale reaches the text layout, at 1.0 and
1.5 in both themes. Device captures confirm both action labels remain readable.
The debug APK was installed without clearing app data. Remaining manual-only
coverage is identified by the `Tip` entries above; this record is not a claim
that remote CI or every app navigation path was exercised.
