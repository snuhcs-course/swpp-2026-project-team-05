# Home headline rolling tests

Source: [Home headline rolling](../features/home-headline-rolling.md).

- Three-second initial trend boundary, staggered 5.5-second initial Issue delay,
  five-second repeat cadence, full fresh dwell after resume, cancellation without
  catch-up, and no timer for zero/one-window content.
  Tested by: `HeadlineRotationTest.initialDelayAndFiveSecondCadenceNeverCatchUp`,
  `HeadlineRotationTest.sparseWindowsStayStaticAndDisposalCancelsTicks`,
  `HeadlineRotationTest.staggeredStartKeepsTheFiveSecondCadence`.
- Window position numbers remain canonical through wrap; taps during the
  transition route to the displayed article. Snapshot replacement starts from
  its first entry without retaining a removed target.
  Tested by: `HeadlineRollingTest.canonicalPositionsAndTargetsSurviveWrapAndReplacement`,
  `HeadlineRollingTest.snapshotReplacementStartsAtTheFirstEntryWithAFullDwell`.
- Expanding trends renders all their entries in order and stops their rolling;
  collapsing starts from the first entry and waits three seconds. Issues remain
  one compact row without expand/collapse controls; their label is fixed during
  horizontal title transitions, and each title opens its own article.
  Scroll/touch, offscreen, paused
  lifecycle, TalkBack and disabled animation pause the local timer.
  Tested by: `HeadlineRollingTest.issueLabelStaysFixedAndTouchDoesNotStealClicks`,
  `HomeHeadlineRollingInstrumentedTest.staggersSectionsAndOnlyTrendsExpand`.
  Tip: verify actual background/offscreen/reduced-motion behavior on the phone;
  controlled component cases do not prove every system accessibility configuration.
- Source selection is still topic-level, with positive 24-hour participation,
  stable ties, Breaking-topic exclusion and at most three distinct candidates.
  `issue` equals the first `issues` entry, or null with an empty list. Query count
  stays bounded as the corpus grows.
  Tested by: `tests.test_reactions.ReactionTests.test_issue_playlist_is_bounded_ordered_and_backwards_compatible`,
  `tests.test_reactions.ReactionTests.test_highlights_empty_errors_and_bounded_queries`.
- Old single-Issue responses still work. Valid optional arrays decode; malformed,
  duplicate or inconsistent optional arrays fall back without inventing topics.
  Tested by: `HomeIssuePlaylistTest.optionalPlaylistKeepsTheSingleIssueFallback`,
  `NewsApiClientTest.reactionsAndHighlightsUseTheirOwnResourcesAndValidateResponses`.
- Existing refresh, Breaking expiry, empty/offline rows, representative IDs,
  ranking numbers and exact click targets remain valid.
  Tested by: `ArticleInteractionTest.highlightsExpireWithElapsedTimeAndDoNotPollOrUseExpiredFailureCache`,
  `PortalNavigationInstrumentedTest.homeHighlightsUseOnlyServerCandidatesAndKeepExactReaderTargets`,
  `PortalNavigationInstrumentedTest.mixedTrendsUseConsecutivePositionsWithoutFillerMovement`.
