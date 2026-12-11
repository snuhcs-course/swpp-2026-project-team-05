# Reader analysis hierarchy test specification

> Android presentation updated by the user-approved 2026-12-07 design. See
> [editorial feature](../features/reader-editorial-ui.md) and
> [current verification](../testing/reader-editorial-ui.spec.md). The layout-specific
> descriptions below are historical unless explicitly updated. The current
> Android comparison contract is exclusively the linked editorial specification;
> Web and grounded-data/navigation assertions below remain applicable.

| Field | Value |
| --- | --- |
| Status | Implemented; intent reviewed from HE feedback |
| Owner | Reader feature owner |
| Source requirements | [`../ui/news-app-v1-ui.md`](../ui/news-app-v1-ui.md) §§6.1–6.5 |
| Last reviewed | 2026-12-07 |

## Scope

The Reader presents analysis in ordinary reader language rather than the
internal vocabulary of the reviewed dataset. Android progressively discloses a
finding without interrupting reading: a fixed scroll-synced annotation dock
precedes an expanded comparison sheet, while direct marker taps remain available.

### Non-goals

- Changing finding selection, comparison grounding, article grouping, or the
  stored A–G rubric.
- Changing stored comparison grounding or finding semantics.

## Preconditions

- A guest or signed-in user opens an article with stored, displayable findings.
- At least one fixture contains multiple findings and multiple comparison
  publishers.

## Postconditions

### Reader hierarchy

- [Component] The active finding is identified as `Finding n of m`; previous and
  next actions change findings without a row of numeric finding buttons.\
  Tested by: `web/src/pages/ArticlePage.test.tsx > ArticlePage analysis rail > separates finding navigation from named comparison sources`
- [Component] A comparison publisher page opens its first-class target article
  in the ordinary Reader with the exact evidence marker as transient context;
  back returns to the source Reader at its preserved scroll position and the
  Web external link remains available; Android keeps in-app reading only.\
  Tested by: `web/src/pages/ArticlePage.test.tsx > ArticlePage comparison navigation > opens a comparison target in Reader context and returns to its source`,
  `com.swpp.team5.frameless.ui.viewmodel.NewsViewModelTest.comparisonReaderNavigationPreservesSourceBackStackAndFocus`
- [Component] Android's comparison sheet offers in-app article reading, with
  no external-original link on the ordinary Reader. Its target
  Reader has no extra comparison-navigation notice, while keeping the exact
  context marker styled and initially scrolled into view. An article with no standalone findings describes that state without treating
  the comparison marker as a finding or an error.\
  Tested by: `web/src/pages/ArticlePage.test.tsx > ArticlePage comparison navigation > opens a comparison target in Reader context and returns to its source`,
  `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > comparisonTargetKeepsMarkedContextWithoutExtraNavigationNotice`,
  `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > comparisonTargetWaitsForLayoutBeforeScrollingToFocusedPassage`,
  `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > readerAnnotationOpensFullComparisonDetail`

### Stored analysis contract

- [Contract] The article-analysis response exposes one proposition-level
  `comparison_overview` per finding independently of its publisher pages.\
  Tested by: `tests.test_news_api.NewsApiTests.test_analysis_projects_source_and_grouped_comparison`
- [Data projection] Each reviewed gold finding owns one proposition overview;
  the multi-publisher gold note is not copied into every pair summary.\
  Tested by: `tests.test_gold_dataset.GoldDatasetConversionTests.test_complete_reviewed_set_is_projected`,
  `tests.test_gold_dataset.GoldDatasetConversionTests.test_product_projection_keeps_only_displayable_gold_differences`

### Android progressive disclosure

- [Regression] The former top comparison-points preview is absent, including
  after delayed analysis and marker-toggle changes. The ordinary header stays
  in place; the dock remains the entry to the existing comparison sheet.\
  Tested by: `NewsScreensInstrumentedTest.readerOmitsTopComparisonPointsWithOrWithoutComparisons`,
  `NewsScreensInstrumentedTest.readerHeaderStaysInPlaceWhenAnalysisArrivesAndToggles`,
  `NewsScreensInstrumentedTest.readerDockKeepsComparisonNavigationWithoutTopPoints`.
- [Component] Turning verified marker styling on or off does not insert ordinary
  instructional content or move the article text; status notices remain reserved
  for loading, partial, unavailable, failed, and empty-result states.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > analysisToggleAddsMarkersWithoutMovingArticleContent`
- [Regression] At the bottom of a long article with a populated annotation dock,
  turning analysis off hides the dock without changing the scroll offset or
  maximum scroll range; turning it back on restores the dock at the same reading
  position. An article without displayable findings has no compensation area.
  Tested by: `NewsScreensInstrumentedTest.analysisToggleAtArticleBottomKeepsScrollRangeAndOffsetWhenDockHides`.
  Tip: add an explicit empty-findings scroll-range comparison; the existing
  zero-finding cases verify dock absence only.
- [Component] An analyzed article keeps one fixed-height annotation dock;
  tapping an in-article marker updates it and opens the existing comparison
  sheet when grounded comparison evidence exists. Source-only markers keep the
  explanation in the dock.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > readerAnnotationOpensFullComparisonDetail`
- [Component] The dock exposes an explicit natural-language comparison action,
  and activating it opens the comparison sheet directly at maximum height.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > readerAnnotationOpensFullComparisonDetail`
- [Component] The comparison sheet exposes a fixed-heading close action and does
  not depend on instructional gesture copy; closing it returns to the same
  persistent dock while preserving the Reader.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > readerAnnotationOpensFullComparisonDetail`
- [Component] The source explanation remains in the static current reference;
  other-article explanations appear only when that peer opens. Generic reporter
  attribution and numeric paging controls are omitted.\
  Tested by: `ReaderEditorialInstrumentedTest.currentArticleAppearsOnceWithoutNeutralityVerdict`,
  `NewsScreensInstrumentedTest.readerAnnotationOpensFullComparisonDetail`.
- [Boundary] The shared overview is a single fallback only when all pair
  summaries are blank; source and pair explanations remain independent.
  Tested by: `ReaderEditorialInstrumentedTest.overviewIsOnlyAFallbackWhenEveryPairSummaryIsBlank`.
- [Component] A source-only finding shows its explanation and labels in the dock
  and exposes no comparison-detail action or empty surface.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > sourceOnlyFindingStaysInDockWithoutDetailAction`
- [Component] Every dock exposes natural-language feature labels. Its explanation
  is capped at two lines and the dock remains 118 dp tall for every finding.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > sourceOnlyFindingStaysInDockWithoutDetailAction`
- [State transition] A direct marker tap immediately selects that finding and
  keeps it through recomposition and detail close. A later user scroll may
  replace it immediately when a different finding enters the eligible band.
  Back with only the dock visible leaves the Reader.\
  Tip: add a device-level back-navigation assertion when the instrumentation
  harness owns the activity navigation stack.
- [Regression] The expanded sheet keeps Material whole-sheet dragging disabled.
  Downward drag on fixed header regions dismisses it; article content dismisses
  only when its own scroll is already at the top, and the close animation starts
  after the gesture is released. Dismissal returns to a clean Reader without
  restoring a transient overlay; the persistent dock remains selected.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > readerAnnotationOpensFullComparisonDetail`,
  `android/app/src/test/java/com/swpp/team5/frameless/ui/screens/NewsReaderInteractionTest.kt > detailSheetDismissesOnlyAfterDeliberateDownwardDrag`
- [Component] Android peers use equal publisher-labelled rows and no floating
  numeric pager; details start collapsed. Tested by:
  `ReaderEditorialInstrumentedTest.sameWordingPublishersRemainIndividuallyReadable`,
  `ReaderEditorialInstrumentedTest.initiallyCollapsedSheetKeepsHeightWhenPeerOpensAndCloses`.
- [Gesture] Horizontal swipes select peers in visible classification order and
  exclude the static current source. Tip: add dedicated boundary swipe coverage;
  row-click regressions do not establish this gesture.
- [Component] Android comparison detail exposes an internal article action;
  selecting it sends the target article and its first exact evidence range to
  Reader navigation rather than opening the publisher URL.\
  Tested by: `android/app/src/androidTest/java/com/swpp/team5/frameless/ui/screens/NewsScreensInstrumentedTest.kt > readerAnnotationOpensFullComparisonDetail`
- [Component] Comparison navigation uses publisher names and exposes the active
  publisher as a tab; it does not add a second `n / m` numeric pager.\
  Tested by: `web/src/pages/ArticlePage.test.tsx > ArticlePage analysis rail > separates finding navigation from named comparison sources`
- [Component] Desktop shows the proposition overview once above publisher tabs
  and does not repeat pair prose after paging.\
  Tested by: `web/src/pages/ArticlePage.test.tsx > ArticlePage analysis rail > separates finding navigation from named comparison sources`

### Reader language

- [Unit] Known A–G categories become reviewed natural-language labels, and an
  unknown internal code is not echoed to the user.\
  Tested by: `web/src/lib/utils.test.ts > findingCategoryLabel > turns internal rubric codes into reader-facing labels`,
  `web/src/lib/utils.test.ts > findingCategoryLabel > does not leak an unknown internal code`
- [Unit] Product dataset explanations and comparison summaries replace local
  source/candidate IDs with publisher names while preserving names such as
  `S&P`.\
  Tested by: `tests.test_gold_dataset.GoldDatasetConversionTests.test_product_copy_does_not_expose_evaluation_article_ids`

## Undefined behavior

- Web publisher tabs may scroll horizontally when their combined labels exceed
  the rail width; v1 does not abbreviate publisher names.
- Android peer order follows the reviewed classification/message presentation
  in `reader-editorial-ui.md`; rows and swipes share one selection. No middle
  sheet anchor or height transition is introduced.
- Navigation focus lasts only for the in-app transition. Reloading or reopening
  the same article normally does not create a comparison-context marker.
- Finding order follows stored display order; Android comparison ordering may
  coalesce equal classifications while preserving article/message membership.

## Korean wrapping regression

Korean article words may wrap between syllables without expanding spaces or
inserting display-only characters. A marker crossing that wrap retains its
original source range and maps to real glyph fragments on both lines.
Tested by: `ReaderBodyLayoutTest.koreanWordsWrapBetweenSyllablesWithoutChangingSourceOrMarkerOffsets`,
`ReaderTextWrappingInstrumentedTest.koreanSyllableWrappingPreservesSourceAndFindingGeometry`.
Tip: verify the installed phone's OEM line-breaking behavior separately from the
SDK 35 host result.

## Human review checkpoint

- [x] The hierarchy and wording were reviewed in response to HE feedback.
- [x] The change does not alter analysis semantics or database relationships.
- [x] Regression assertions are derived from the reviewed UI behavior.
