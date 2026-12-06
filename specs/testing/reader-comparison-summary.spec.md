# Reader header without comparison points

| Field | Value |
| --- | --- |
| Status | Removal intent approved by user request on 2026-12-01 |
| Owner | Android Reader owner |
| Source requirements | [`../features/reader-comparison-summary.md`](../features/reader-comparison-summary.md); [`../ui/news-app-v1-ui.md`](../ui/news-app-v1-ui.md) §6 |
| Last reviewed | 2026-12-03 |

## Scope

Remove only the Android Reader's top `비교 포인트` preview. The fixed annotation
dock, highlighted expressions, comparison sheet and target Reader navigation
remain the comparison flow. The previous section's selection and rendering
tests are superseded by this explicit product decision.

## Preconditions

An article is open with analysis loading, no findings, source-only findings, or
multiple findings with valid comparisons. Analysis may arrive after article
layout and the analysis toggle may change while the Reader remains open.

## Postconditions

- The Reader never renders the top comparison heading, paired publisher rows or
  `표현 비교 보기` action, even with multiple valid comparisons. A qualifying
  article still has its populated annotation dock. Tested by:
  `NewsScreensInstrumentedTest.readerOmitsTopComparisonPointsWithOrWithoutComparisons`.
- Metadata and title use the existing ordinary Reader spacing with no replacement
  section or reserved gap. Loading analysis or toggling marker display does not
  move the title to make room for a top preview. Tested by:
  `NewsScreensInstrumentedTest.readerHeaderStaysInPlaceWhenAnalysisArrivesAndToggles`.
- The dock retains exact expressions, stored explanations, publisher diversity
  and selection of the first non-blank target marker. Tested by:
  `ScrollSyncedAnalysisPeekTest.peekContentKeepsTwoPublisherDiverseExactMarkersAndCountsTheRest`,
  `ScrollSyncedAnalysisPeekTest.sourceOnlyPeekHasNoComparisonRows`.
- Tapping the dock opens the same comparison sheet with the current comparison
  presentation and publisher pager defined in
  [`news-app-v1-ui.md`](../ui/news-app-v1-ui.md) §6.3. Closing it returns to
  the populated dock; opening it again still routes `이 기사 읽기` to the
  compared article. Tested by:
  `NewsScreensInstrumentedTest.readerDockKeepsComparisonNavigationWithoutTopPoints`,
  `NewsScreensInstrumentedTest.readerAnnotationOpensFullComparisonDetail`.
- Repeated marker taps, scroll-driven selection, the 118 dp dock and return
  navigation retain their existing behavior. Tested by:
  `NewsScreensInstrumentedTest.expressionTapsOpenExactComparisonRegardlessOfCurrentSelection`,
  `NewsScreensInstrumentedTest.sourceOnlyMarkerTapsAcknowledgeWithoutOpeningDetails`,
  `ScrollSyncedAnalysisPeekTest.clusteredFindingsReceiveReachableOrderedTargets`,
  `NewsScreensInstrumentedTest.sourceOnlyFindingStaysInDockWithoutDetailAction`,
  `NewsViewModelTest.comparisonReaderNavigationPreservesSourceBackStackAndFocus`.

## Boundaries

No backend, schema, stored analysis, Web, economic lens or tutorial redesign.
There is no new summary algorithm, ranking, generated explanation or alternate
comparison entry above the title.
