# Economic lens test specification

| Field | Value |
| --- | --- |
| Status | Implemented for the mapped cases; formal intent review not recorded |
| Owner | Analysis |
| Source requirements | `specs/features/economic-lens.md`; `GET /api/v1/articles`; `GET /api/v1/articles/{id}/analysis`; Web feed and reader; Android reader |
| Last reviewed | 2026-12-04 (Android outlet press feedback); earlier lens oracles retained |

## Scope

The `ECONOMY` category in the feed, the import of a reviewed economic lens (event keyword and views), its projection
in the reader analysis with the other outlets' views, and its display on the Web and Android readers.

### Non-goals

- The quality of the economic pipeline's judgments and phrases (measured offline against human labels, not in CI).

## Preconditions

- An economy cluster imported through `news_import.import_dataset`, or created directly in tests.

## Postconditions

### Feed

- [Integration] `category=ECONOMY` lists only economy articles; the politics feed does not list them.\
  Tested by: `tests.test_news_api.EconomicLensApiTests.test_economy_feed_lists_only_economy_articles`
- [Integration] An unknown category is rejected and the field message names the three sections.\
  Tested by: `tests.test_news_api.EconomicLensApiTests.test_unknown_category_names_all_three_fields`
- [Component] The Web header links to the economy section and the feed asks for `ECONOMY` articles.\
  Tested by: `web/src/pages/FeedPage.test.tsx › opens the economy section from the header and asks for economy articles`

### Import

- [Integration] An economy article keeps its event and its views as reviewed.\
  Tested by: `tests.test_news_import.NewsDatasetImportTests.test_economy_cluster_keeps_the_event_and_the_article_view`
- [Integration] Loan soundness (`credit_quality`) and policy stance (`monetary_policy`) are known channels.\
  Tested by: `tests.test_news_import.NewsDatasetImportTests.test_loan_soundness_and_policy_stance_are_known_channels`
- [Integration] A lens whose sentence does not match its offsets, whose phrase is not in its sentence, with an
  unknown stance or channel, with no event, with more than two views, or on a non-economy cluster is rejected and
  nothing is stored.\
  Tested by: `tests.test_news_import.NewsDatasetImportTests.test_economic_lens_that_does_not_match_its_article_is_rejected`

### Reader API

- [Integration] The analysis of an economy article carries the event, its views and the other outlets' views
  (articles without a lens left out), and nothing else.\
  Tested by: `tests.test_news_api.EconomicLensApiTests.test_analysis_carries_the_event_the_article_view_and_the_other_outlets_views`
- [Integration] A hidden outlet and a view whose sentence no longer matches the article are left out.\
  Tested by: `tests.test_news_api.EconomicLensApiTests.test_hidden_outlet_and_stale_view_are_left_out`
- [Integration] An article without a lens answers `economic: null`.\
  Tested by: `tests.test_news_api.EconomicLensApiTests.test_article_without_economic_lens_answers_null`,
  `tests.test_news_api.NewsApiTests.test_ready_article_can_have_zero_findings`

### Web reader

- [Component] The reader shows the event and this article's views (phrase and how it sees the event), marks the view
  sentence and its phrase, and lists the other outlets with their views, without their titles.\
  Tested by: `web/src/pages/ArticlePage.test.tsx › shows the event, this article's view in its own words, and how the other outlets see it`
- [Component] An article without a lens shows neither economic section.\
  Tested by: `web/src/pages/ArticlePage.test.tsx › shows no economic lens for an article without one`

### Android reader

- [Component] Keep the outlet article actions under each view-card label. With
  two outlets and the light and dark themes, each 48dp button shows its 24dp
  logo, a visible neutral surround and a small up-right arrow at rest. Each
  accessible name is `<publisher> 기사 열기`. A held touch changes the surround,
  release opens the intended article once, and cancellation returns to idle
  without navigation.\
  Tested by: `ViewCardPublisherButtonInstrumentedTest.pressFeedbackIsVisibleAndCancelledPressDoesNotNavigate`,
  `ViewCardPublisherButtonInstrumentedTest.releasingEachLogoOpensOnlyItsOwnArticle`.
- [Component] When the view-card row is too narrow, all outlets wrap with their
  own touch targets. Compact logos in the comparison glance still represent a
  group, and the overflow counter represents the logos outside its limit.\
  Tested by: `ViewCardPublisherButtonInstrumentedTest.narrowRowsWrapWithoutDroppingOutlets`,
  `PackedLogosInstrumentedTest.logosPastTheLimitAreCounted`.
- [Unit] The analysis decodes the event, this article's views with their title or body ranges (code points mapped to
  UTF-16; a view that no longer matches has none) and the other outlets' views.\
  Tested by: `android/app/src/test/java/com/swpp/team5/frameless/data/NewsAnalysisMapperTest.kt › economicLensDecodesAndMapsTheViewOntoTheArticle`

## Android outlet feedback verification — 2026-12-04

Both `ViewCardPublisherButtonInstrumentedTest` cases passed on the connected
Galaxy S22. Held-press surround pixels changed in light and dark themes,
cancelled presses returned to idle without navigation, artwork remained 24dp
inside 48dp buttons, and each released button emitted its own article ID once.
