# Android editorial surface polish

The approved December 7 mockups update search, Home subscriptions, Reader
reactions, and MY. Start in a light or dark theme with search results, two or
more subscribed publishers, confirmed reactions, and a signed-in profile.
Exercise each screen independently with fixture data.

- Search starts with the editable search field, underline filters, and result
  headlines. Publisher and category appear below each headline, followed by a
  matching excerpt when available. The repeated query banner is absent. Empty,
  loading, retry, and pagination states continue to work.
  Tested by: `FeedReadingGuideInstrumentedTest.singleCharacterSearchUsesNormalResultsAndEmptyStateWithoutResetAction`.
- Choosing a subscribed publisher changes only the list beneath the selector.
  The selected name uses a purple underline, and every publisher and article
  remains reachable. The Home section keeps the existing image-pair rule.
  Tested by: `PortalNavigationInstrumentedTest.homePublisherLogosChangeTheArticlesBelow`.
- The five existing reaction icons remain. Icons share a row with the counts
  at the default text size. Labels, exact accessible counts, pending feedback,
  retry and select/deselect behavior remain available. Allow a taller layout
  where enlarged text or wide numbers need it.
  Tested by: `ArticleReactionsInstrumentedTest.fiveOriginalVectorsKeepSelectionCountsAndPendingGeometryInBothThemes`
  and `ArticleReactionsInstrumentedTest.allReactionsRemainReadableWithLargeTextOnANarrowPhone`.
- MY presents current analysis, vibration, appearance, and subscription values
  at the trailing edge of the label rows. The analysis row directly toggles
  both ways, independently of vibration, and exposes its state as a switch.
  Both guest and signed-in readers use the same device-local preference.
  Other row destinations, identity fallback, signed-out entry and logout
  remain available.
  Tested by: `NewsScreensInstrumentedTest.profileTogglesDefaultAnalysisInlineWithoutChangingVibration`
  and `NewsViewModelTest.readerLoadsArticleAndAnalysisAndKeepsAnalysisPreference`.
  Tested by: `NewsScreensInstrumentedTest.profileHidesGeneratedSocialUsernameAndGuestPromptForSignedInAccount`.

Search ranking, count calculation, subscription ordering, and the accuracy of
article analysis are outside the scope of this presentation change.
