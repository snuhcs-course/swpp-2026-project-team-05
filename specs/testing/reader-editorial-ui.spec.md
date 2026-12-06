# Editorial Reader analysis verification

Intent: implement the approved 2026-12-07 “읽기 중심” proposal using existing
stored analysis, while preserving every source and grounded comparison route.
Source: `specs/features/reader-editorial-ui.md`.

Preconditions: a view card with populated and empty groups; a finding with base,
message groups, same-wording publishers, and an ungrouped comparison; stored context
and pair explanations. No network or real model is required by deterministic tests.

## Postconditions

- Every comparison detail starts collapsed, and opening/collapsing details does
  not resize the full-height sheet. Tip: automated regression coverage deferred
  at the user’s explicit request; this follow-up is install-and-merge only.

- The view summary remains verbatim, initially collapsed, and expanding reveals
  the actual nonempty groups and article links. Tested by:
  `ReaderEditorialInstrumentedTest.viewCardDisclosesActualGroupsWithoutEmptySections`.
- The publisher count deduplicates publishers without conflating them with
  perspectives; legacy count-only entries require no invented links. Tested by:
  `ReaderEditorialModelTest.publisherCountUsesDistinctPublishers`;
  `ReaderEditorialModelTest.legacyCountOnlyCardUsesStoredCounts`.
- Group construction preserves base, message headlines, same-wording versions,
  and uncovered pages. Tested by:
  `ExpressionPairTest.storedGroupsOrderThePagesAndPackSameWordingOutletsIntoOneRow`.
- Selecting any same-wording publisher shows its own context/explanation and
  opens that exact complete article after dismissing. Tested by:
  `ReaderEditorialInstrumentedTest.sameWordingPublishersRemainIndividuallyReadable`.
- Missing pair explanation adds no substitute from another page; source-only
  and uncovered rows remain available. Tested by:
  `ReaderEditorialModelTest.emptySummaryDoesNotBorrowAnotherExplanation`;
  `ReaderEditorialInstrumentedTest.sourceAndUncoveredRowsStayReachable`.
- Empty comparisons produce no sheet; long content has a single vertical scroll
  region and retains its final action. Tested by:
  `ReaderEditorialInstrumentedTest.emptyComparisonsDoNotOpenSheet`.
  Tip: inspect long lists and 1.3x font scale on the connected phone.
- Tapping an open wording row collapses its detail and tapping again restores
  the same selected publisher, including a shared-wording row. Tested by:
  `ReaderEditorialInstrumentedTest.openRowCollapsesAndReopensWithoutChangingPublisher`.
- The current article appears only in its top reference; its base/message
  membership remains there and shared-wording outlets remain reachable. Tested by:
  `ReaderEditorialModelTest.currentOnlyRowsAreRemovedButSharedOutletsArePreserved`;
  `ReaderEditorialInstrumentedTest.currentArticleAppearsOnceWithItsBaseMembership`.
- Light and dark colors, the top-level spacing and selected inline detail match
  the approved proposal. Tip: compare connected-phone screenshots in both modes;
  pixel fidelity is not established by unit tests.
- Header close, Reader back stack, scroll-synchronized highlighting and in-app
  comparison navigation remain intact. Tested by:
  `NewsScreensInstrumentedTest.readerAnnotationOpensFullComparisonDetail`;
  `NewsViewModelTest.comparisonReaderNavigationPreservesSourceBackStackAndFocus`.

Undefined: this change does not judge or rewrite generated classifications. An
unknown stance keeps its stored message headline with a neutral visual treatment.

## Group hierarchy follow-up

Preconditions: interleaved FAVOR / AGAINST / NONE message groups; multiple
versions per group; current article either inside or outside the base; repeated
article-side keys and generic versus specific focus labels.

- Equal stances (and equal fallback tone/category headings) appear together with
  one heading, preserving distinct messages and all publishers. Tip: deferred
  automated regression coverage under the user's no-additional-tests request.
- The current source has a quiet reference area and appears once; stored base
  outlets never receive a neutrality/correctness label or privileged emphasis.
  Other base outlets are shown as “다른 표현”. Tip: inspect both source/base
  states on device; additional testing was explicitly excluded by the user.
- Each side heading shows its total distinct publisher count without logos;
  every child keeps its stored label and its own right-aligned links, including
  generic labels. A neutral side with three disjoint two-publisher children
  shows 6 at the parent and two links per child. Tip: inspect this real-data
  case and equivalent favor/against/relative-side cases when testing resumes.
- Message headlines appear on opening their own detail only, with that page's
  context and explanation; initial collapse, full sheet height and toggle
  behavior persist. Tip: update UI automation for this presentation when
  testing resumes; previous tests asserting initial headline visibility are
  superseded by this explicitly approved interaction.

- The selected finding's dock explanation is present verbatim in the current
  reference on initial open, independent of the comparison expansion state.
  Long text wraps in the existing scroll area; blank text adds no paragraph.
  Other outlets retain their own expanded pair explanation. Tip: add a
  regression for distinct source/pair texts and initial collapsed state when
  testing resumes; the user explicitly requested no additional tests now.

- The grey current reference is static and has no chevron, click action or
  expanded duplicate passage. Swiping visits other comparison articles only.
  Tip: update source-row/swipe UI regression assertions when testing resumes;
  this approved behavior supersedes the previous source-row return action.

## Peer article rows

Preconditions: the News1 justice-minister case has Hankook Ilbo and Asia Economy
in one stored base; their evidence markers differ. Also include identical-marker
outlets in a shared version and multiple message groups with one stance.

- All compared articles render as peer rows using their own publisher and marker,
  even for shared wording; stored group membership is unchanged. Tip: automate
  the real-data case and identical-marker case when testing resumes; additional
  local tests remain excluded by the user's instruction.
- Tapping or collapsing one row affects only that article's detail; its own
  explanation and exact read destination remain connected. No nested outlet
  selectors or representative publisher row remains. Tip: replace the previous
  shared-wording-selector UI assertions with peer-row assertions when tests resume.
