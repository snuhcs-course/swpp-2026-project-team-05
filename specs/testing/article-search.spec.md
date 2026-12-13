# Article search v1 test specification

| Field | Value |
| --- | --- |
| Status | Implemented; intent review inherited from the product specification |
| Owner | Article search feature owner |
| Source requirements | [`../features/news-app-features.md`](../features/news-app-features.md) §§2–8 |
| Last reviewed | 2026-11-25 |

## Scope

Guests and signed-in users search the complete feed-visible article corpus from
Web and Android. Django owns normalization, filtering, deterministic ranking,
excerpts, and cursor integrity. Clients own query state, debounce, and
restoration of the ordinary feed.

### Non-goals

- Semantic search, suggestions, typo correction, and searching analysis text or
  comparison-only articles.
- Proving the editorial quality of an article or its analysis.

## Preconditions

- The request has no credentials or a valid session.
- Searchable rows have `visibility=VISIBLE` and `is_feed_visible=true`.
- A non-empty `q` normalizes to 1–100 characters; blank keeps ordinary feed behavior.
- Category, publisher, limit, and cursor use the existing article-feed contract.

## Postconditions

### Backend success

- [Unit] A query is Unicode-normalized, trimmed, and has internal whitespace
  collapsed.\
  Tested by: `tests.test_article_search.ArticleSearchTextTests.test_query_is_trimmed_whitespace_collapsed_and_unicode_normalized`
- [Integration] Title, body, and case-insensitive publisher matches are returned;
  a body match has a grounded excerpt and a publisher-only match does not.\
  Tested by: `tests.test_news_api.NewsApiTests.test_search_matches_title_body_and_publisher`
- [Integration] Match tiers are ordered title, publisher, then body regardless of
  publication recency across tiers.\
  Tested by: `tests.test_news_api.NewsApiTests.test_search_ranks_title_then_publisher_then_body`
- [Integration] Category and publisher filters compose with search, and hidden or
  comparison-only articles never appear.\
  Tested by: `tests.test_news_api.NewsApiTests.test_search_combines_filters_and_excludes_non_feed_articles`
- [Integration] `total_count` is exact for the active corpus or category filter after feed-visibility
  filters and remains the pre-cursor total on later pages; ordinary feed pages
  omit the field.\
  Tested by: `tests.test_news_api.NewsApiTests.test_search_total_count_matches_each_visible_category_before_pagination`, `tests.test_news_api.NewsApiTests.test_search_validates_query_length_and_feed_shape_is_unchanged`
- [Integration] With `include_total=0`, search omits the count and performs no
  SQL count. One- and two-character queries preserve the counted mode's
  tier order, snippets, and subsequent pages, including ties and overlapping
  matches. Short mixed-script and Latin terms still ignore letter case. A bad
  flag is rejected without a search. Tested by:
  `tests.test_news_api.NewsApiTests.test_count_free_search_preserves_tiers_and_cursor`,
  `tests.test_news_api.NewsApiTests.test_search_rejects_invalid_include_total`.
- New client requests opt out only when searching, and Android's All-search
  event keeps the correct result count bucket from page size plus continuation.
  Tested by: `articleQueryString > encodes search, filters, and cursor without losing repeated publishers`,
  `NewsApiClientTest.newsEndpointsParseFeedDetailAndGroundedComparison`,
  `NewsViewModelTest.searchWithoutTotalUsesItsContinuationToRecordTheTopBucket`.
- PostgreSQL migrations preserve existing records and keep title/body search
  indexes current with later writes. Tip: record isolated PostgreSQL migration,
  data insertion, query plan and pipeline verification separately.
- [Unit] A body excerpt is grounded, bounded to the configured maximum, and uses
  ellipses when surrounding text is omitted.\
  Tested by: `tests.test_article_search.ArticleSearchTextTests.test_excerpt_is_bounded_and_contains_the_grounded_match`
- [Unit] A query absent from the body produces no excerpt.\
  Tested by: `tests.test_article_search.ArticleSearchTextTests.test_excerpt_is_none_without_a_body_match`
- [Integration] Search pagination continues without duplicating the first row and
  a cursor is rejected under a different query.\
  Tested by: `tests.test_news_api.NewsApiTests.test_search_cursor_is_bound_to_query_and_paginates_ranked_results`
- [Integration] A missing query preserves the ordinary feed response shape.\
  Tested by: `tests.test_news_api.NewsApiTests.test_search_validates_query_length_and_feed_shape_is_unchanged`
- [Integration] `scope=ALL` search is public and returns non-personalized flags
  to a guest; `scope=FOLLOWING` remains authentication-required.\
  Tested by: `tests.test_news_api.NewsApiTests.test_public_news_reads_allow_guests_and_disable_personalization`,
  `tests.test_news_api.NewsApiTests.test_personalized_news_operations_still_require_authentication`

### Backend errors and boundaries

- [Integration] One-character and 100-character queries are accepted; queries
  longer than 100 characters return a field-specific validation error.\
  Tested by: `tests.test_news_api.NewsApiTests.test_search_validates_query_length_and_feed_shape_is_unchanged`
- [Integration] Invalid or tampered cursors use the existing `INVALID_CURSOR`
  response.\
  Tested by: `tests.test_news_api.NewsApiTests.test_feed_rejects_tampered_cursor`
- [Integration] Results within the same match tier are newest-first with article
  ID as the stable tie-breaker.\
  Tip: add a same-tier fixture with equal and unequal publication timestamps.
- [Unit] An excerpt containing stored angle brackets remains plain data and never
  becomes server-provided HTML.\
  Tip: add an excerpt case containing HTML-like source text.

### Web client

- [Component] One non-blank character searches the full corpus and remains in
  the field after zero matches, without a minimum-length warning.\
  Tip: add a one-character Web component assertion. Backend and Android
  one-character boundaries below remain automated. Query retention on empty
  results is covered by `web/src/pages/FeedPage.test.tsx > resets the search filter when the query changes and shows a plain message for no results`.
- [Unit] Search query, category, repeated publisher filters, and cursor are URL
  encoded without losing values.\
  Tested by: `web/src/lib/api.test.ts > articleQueryString > encodes search, filters, and cursor without losing repeated publishers`
- [Unit] Ordinary feed requests omit search-only parameters.\
  Tested by: `web/src/lib/api.test.ts > articleQueryString > keeps the ordinary feed request free of search-only parameters`
- [Unit] A corpus-wide search omits the category parameter.\
  Tested by: `web/src/lib/api.test.ts > articleQueryString > omits category for a corpus-wide search`
- [Component] Search input remains local and does not mutate the URL. Korean IME
  composition does not submit an unfinished query; after composition ends,
  debounce sends only the final normalized query.\
  Tested by: `web/src/pages/FeedPage.test.tsx > keeps IME input local and searches only after composition ends`
- [Component] A new query first searches the full corpus, keeps ordinary feed
  navigation and URL state intact, then requests a category only when its search
  filter is selected. No result-count badges are rendered.\
  Tested by: `web/src/pages/FeedPage.test.tsx > filters search results by section without changing feed navigation`
- [Component] Failure and retry belong to the active Web filter; an empty
  category offers a return to All results. Cache reuse is not established by this case.\
  Tested by: `web/src/pages/FeedPage.test.tsx > retries a failed search filter and points an empty filter back to all results`
- [Component] Clear returns to feed; filter changes reset pagination; loading,
  empty, and error states remain distinct.\
  Tip: extend `FeedPage.test.tsx` with filter and failure-state cases.
- [Acceptance] Selecting a result opens the existing article route.\
  Tip: verify through the Iteration 3 acceptance procedure after deployment.

### Android client

- [Unit] The API client encodes the query with repeated publishers and parses the
  optional excerpt.\
  Tested by: `com.swpp.team5.frameless.data.NewsApiClientTest.newsEndpointsParseFeedDetailAndGroundedComparison`
- [Unit] The repository forwards the active query through the authenticated news
  service.\
  Tested by: `com.swpp.team5.frameless.data.NewsRepositoryTest.preferencesRoundTripAndNetworkCallsUseAuthenticatedService`
- [Unit] One non-blank character is searchable; empty input does not search. Rapid input is
  debounced to the latest query; the full corpus is searched first; closing
  search restores the existing feed.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.NewsViewModelTest.searchDebouncesServerQueryAndClosingRestoresFeed`
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.NewsViewModelTest.singleCharacterSearchSupportsDebounceAndImmediateSubmit`
- [Component] One-character search exposes the normal filters and results. A
  zero-result search retains its editable query without a re-enter/clear CTA.\
  Tested by: `com.swpp.team5.frameless.ui.screens.FeedReadingGuideInstrumentedTest.singleCharacterSearchUsesNormalResultsAndEmptyStateWithoutResetAction`
- [Unit] Clearing the field inside search shows only the prompt: no query, no
  filter sections, no request; closing search still restores the feed.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.NewsViewModelTest.clearingTheSearchFieldShowsOnlyThePromptWithoutReloadingTheFeed`
- [Component] An empty search shows its corpus and searchable fields. Entering
  a query replaces this prompt with the regular search states.
  Tested by: `FeedReadingGuideInstrumentedTest.singleCharacterSearchUsesNormalResultsAndEmptyStateWithoutResetAction`.
- [Component] Search exposes dedicated All, Politics, and Society filters without
  count badges; All can contain mixed-category rows and a selected category shows
  only that filter's rows. A category with no matches offers an explicit return
  to the existing All results, and selecting filters releases input focus.\
  Tested by: `com.swpp.team5.frameless.ui.screens.NewsScreensInstrumentedTest.searchUsesAllPoliticsAndSocietyFiltersWithoutCountBadges`
- [Unit] Failure and retry are isolated to one Android search filter.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.NewsViewModelTest.searchRetriesOneFilterWithoutDiscardingTheOther`
- [Unit] A response from a request that became obsolete after a newer request
  started cannot replace the newer result.\
  Tip: add a controllable delayed data source and complete requests out of order.
- [Component] Empty, initial-error, and next-page-error search states render
  distinctly and a result opens Reader.\
  Tip: add focused Compose tests when the device test harness covers search.

## Undefined behavior

- Ordering is not a semantic-relevance, popularity, truthfulness, or balance
  judgment.
- Results may change when article visibility, feed membership, stored text, or
  publication metadata changes.
- v1 makes no latency guarantee for a future corpus size beyond using bounded
  server-side pagination.

## Test design

| Risk or partition | Representative cases | Oracle source |
| --- | --- | --- |
| Search field | title / publisher / body / no match | Product spec §2.3 |
| Query boundary | empty / whitespace / 1 / 2 / 100 / 101 characters | Product spec §§2.3, 3.2 |
| Corpus membership | visible feed / comparison-only / hidden | Product spec §2.2 |
| Ordering | cross-tier / same-tier timestamp / ID tie | Product spec §2.4 |
| Cursor state | same context / changed query / changed filter / tampered | Product spec §3.1 |
| Client state | pre-search / pending / All/category filter / active-filter failure / empty / restored feed | Product spec §§5–6 |

## Human review checkpoint

- [x] Behavior is traceable to the reviewed article-search product specification.
- [x] Current executable tests are mapped without claiming uncovered UI behavior.
- [ ] Add the explicit same-tier, HTML-like excerpt, stale-response, and component
  tests recorded above.


## Legacy captions in search previews

With a stored body containing a legacy pipe-wrapped caption or photo credit,
search still ranks and matches the original stored text. The returned excerpt
omits the outer pipes on complete caption/credit lines and keeps the readable
words, inline pipes and the length limit. Ordinary article detail, its content
hash and evidence offsets do not change.
Tested by: `tests.test_article_search.ArticleSearchTextTests.test_excerpt_omits_only_legacy_caption_wrappers`.

## Search prompt wrapping

- An empty search field shows two short lines explaining corpus scope and
  searchable fields. At narrow widths or enlarged type, short Korean words
  that fit on a line wrap as units. Tested by:
  `FeedReadingGuideInstrumentedTest.searchPromptWrapsOnWordBoundariesAtLargeFontSize`.
- Search inputs and article typography retain their existing wrap policies.
  Tip: exercise a narrow article and active search input on Android.
