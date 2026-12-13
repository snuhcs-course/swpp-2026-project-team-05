# Editorial Reader analysis verification

Source of truth: [reviewed feature](../features/reader-editorial-ui.md), including
the December 7 user decisions in PRs #176–#182. Fixtures are local and deterministic;
no publisher site, production credentials, DB mutation or live model is required.
`Tested by` identifies the regression case, not proof that it ran in this review.
Actual execution and outstanding device checks are recorded separately below.

## Intent and partitions

Check article side/focus hierarchy independently from sentence-level message
classification. Cover current article inside/outside the base; current-only and
shared bases; identical/different markers within one stored version; interleaved
FAVOR/NONE/AGAINST groups; uncovered pages; missing pair/source explanation;
legacy count-only cards; collapsed/open/changed finding states. Do not equate
NONE, tone FACT or base membership with each other or with correctness.

## Postconditions

- Summary stays verbatim and initially collapsed; opening reveals nonempty
  groups and exact article links and closing hides them. Tested by:
  `ReaderEditorialInstrumentedTest.viewCardDisclosesActualGroupsWithoutEmptySections`.
- The collapsed perspective heading identifies the current article's
  publisher by name and logo. The expanded group list states the comparison
  reference and retains every stored heading and article destination.
  Tested by: `ReaderEditorialInstrumentedTest.viewCardDisclosesActualGroupsWithoutEmptySections`.
  Tip: check the compact heading at enlarged text and the standalone and nested
  economic lens on device.
- Total publisher counts deduplicate publishers, including legacy cards;
  repeated side keys keep all generic/specific focus labels and links. Tested by:
  `ReaderEditorialModelTest.publisherCountUsesDistinctPublishers`,
  `ReaderEditorialModelTest.legacyCountOnlyCardUsesStoredCounts`,
  `ReaderEditorialModelTest.repeatedViewSidesPreserveGenericAndSpecificChildrenAndArticleLinks`.
- A neutral side with three disjoint two-publisher children shows six at its
  parent and retains every child/link. Tested by:
  `ReaderEditorialInstrumentedTest.disclosureParentCountsAllChildrenWithoutPromotingGenericChild`.
- Exact equal stance keys coalesce for FAVOR, NONE and AGAINST without merging
  messages/versions. Equal fallback headings coalesce without inferring stance.
  Tested by: `ReaderEditorialModelTest.allEqualStancesCoalesceWithoutMergingMessagesOrVersions`,
  `ReaderEditorialModelTest.fallbackBucketsMatchExactHeadingsWithoutGuessingStance`.
- Stored membership survives source-row filtering, including shared versions
  and uncovered pages. Tested by:
  `ReaderEditorialModelTest.currentOnlyRowsAreRemovedButSharedOutletsArePreserved`,
  `ExpressionPairTest.storedGroupsOrderThePagesAndPackSameWordingOutletsIntoOneRow`
  (the latter verifies analysis grouping, not the current peer-row rendering).
- Identical wording remains independently readable with exact per-article
  explanations and destinations; shared-base articles with different markers
  render their own phrases in equal rows and label the shared base
  `어조 분류 없음`. Tested by:
  `ReaderEditorialInstrumentedTest.sameWordingPublishersRemainIndividuallyReadable`,
  `ReaderEditorialInstrumentedTest.sharedBaseArticlesUseTheirOwnMarkersInPeerRows`.
- The current reference appears once without a neutrality verdict or click
  action and retains the dock explanation; uncovered peers remain readable.
  Tested by: `ReaderEditorialInstrumentedTest.currentArticleAppearsOnceWithoutNeutralityVerdict`,
  `ReaderEditorialInstrumentedTest.sourceReferenceStaysStaticAndUncoveredRowsRemainReadable`.
- Details begin collapsed and the sheet keeps its height when a peer opens or
  closes. Reopening a row restores that peer rather than another publisher.
  Tested by: `ReaderEditorialInstrumentedTest.initiallyCollapsedSheetKeepsHeightWhenPeerOpensAndCloses`,
  `ReaderEditorialInstrumentedTest.openRowCollapsesAndReopensWithoutChangingPublisher`.
- Dividers separate classifications only and remain unchanged by expansion.
  Tested by: `ReaderEditorialInstrumentedTest.dividersOnlySeparateClassificationsRegardlessOfExpansion`.
- Missing pair explanation never borrows from a different article. Empty
  comparisons create no sheet. Tested by:
  `ReaderEditorialModelTest.emptySummaryDoesNotBorrowAnotherExplanation`,
  `ReaderEditorialInstrumentedTest.emptyComparisonsDoNotOpenSheet`.
- Marker/dock entry preserves the exact finding, its visible source explanation,
  initial collapse, Reader geometry and close/re-entry behavior. Tested by:
  `NewsScreensInstrumentedTest.expressionTapsOpenExactComparisonRegardlessOfCurrentSelection`,
  `NewsScreensInstrumentedTest.readerAnnotationOpensFullComparisonDetail`.
- Compared context is grounded, omits full article content/external actions and
  opens the exact ordinary Reader after dismissal. Tested by:
  `ExpressionPairInstrumentedTest.eachPageShowsTheComparedSentenceWithoutThePairCard`,
  `ExpressionPairInstrumentedTest.comparisonSheetKeepsInAppReadingAndOmitsExternalLink`,
  `NewsViewModelTest.comparisonReaderNavigationPreservesSourceBackStackAndFocus`.
- Swipe navigation follows displayed row order, excludes the static current
  reference, and clamps at both ends. Tip: add a device swipe regression with
  interleaved stored stances; grouping tests alone do not establish gestures.
- Changing the selected finding resets the open peer and source explanation;
  blank source explanation reserves no paragraph. Tested by:
  `ReaderEditorialInstrumentedTest.findingChangeResetsDetailAndBlankSourceAddsNoParagraph`.
- The overview appears only when all pair summaries are blank, while source
  explanation remains independent. Tested by:
  `ReaderEditorialInstrumentedTest.overviewIsOnlyAFallbackWhenEveryPairSummaryIsBlank`.
- Source explanation wraps fully; light/dark appearance, right-aligned logos,
  narrow widths and large text preserve every publisher/action. Tip: inspect
  both themes at 1.3x font scale; unit tests do not establish pixel fidelity.
- Top-only downward dismissal, Back, coach and scroll/haptic behavior remain
  intact. Tip: retain the dedicated Reader/coach regressions and a device
  dismissal check; this file does not claim new gesture execution evidence.

- Step 3 keeps its coach card and actions fixed while comparison evidence
  scrolls. Completing the step hides the card, and the previous-step action
  still invokes the existing callback. The ordinary sheet has no coach card.
  Tip: compare the step 3 background with steps 1–2 in both themes.
  Tested by: `ReaderEditorialInstrumentedTest.comparisonCoachStaysFixedWhileEvidenceScrolls`.

## Execution record

This review updates obsolete assertions that expected nested outlet selectors,
initially open details, a clickable current source or a neutrality label. Those
were superseded by explicit user-approved behavior, not removed to hide failures.
Execution results are recorded in
[the review record](recent-main-review-20261207.md).
Android device UI execution must not be inferred from compilation or JVM results.

## Undefined behavior

This UI does not reclassify generated analysis or judge the correctness of a
stored base. Unknown data retains its fallback route; no publisher is promoted
to an objective reference. Classification/model quality evaluation is separate.
