# Publisher directory filters and ordering

## Intent and scope

Make publishers easy to find alphabetically or revisit in subscription order.
Use the existing account relationship and timestamps. No new persistence table,
ranking service, custom reordering, or article/feed ordering change is needed.
Source: `specs/features/news-app-features.md` §11 and the user request of 2026-12-02.

## Preconditions

Catalog eligibility and authentication rules are unchanged. Existing publishers
and subscriptions remain valid. An older server missing `follow_order` is
supported with a deterministic name-order fallback.

## Postconditions

1. The eligible catalog uses Korean-first normalized name order, ignores Latin
   case, preserves displayed names, and breaks ties by code. Each item has
   nullable zero-based `follow_order`, scoped to its viewer. Projection still
   uses two queries and fetches no article bodies. Tested by:
   `NewsApiTests.test_publisher_name_order_and_private_follow_positions`,
   `NewsApiTests.test_summary_projections_skip_large_fields_without_extra_queries`.
2. Kept subscriptions retain timestamps, new subscriptions append, re-following
   moves an outlet to the end, and exact timestamp ties use catalog name order.
   PUT returns confirmed codes in that order. Tested by:
   `NewsApiTests.test_subscription_order_survives_replacement_and_refollow`,
   `NewsApiTests.test_subscription_timestamp_ties_use_name_order`.
3. Android preserves API order metadata and the ordered mutation response;
   Home selection and logos use the same FIFO projection. Missing metadata has
   a stable fallback. Tested by: `NewsApiClientTest.newsEndpointsParseFeedDetailAndGroundedComparison`,
   `PublisherOrderingTest.catalogAndSubscriptionsUseTheirOwnStableOrders`,
   `NewsViewModelTest.confirmedSubscriptionOrderControlsHomeSelection`.
4. Both publisher screens expose selected `전체` / `구독` controls with 48dp
   touch targets. Filtering and publisher name search are local, account changes
   reset transient directory state, and each mode retains its scroll position
   through publisher detail/back. Tested by:
   `PublisherDirectoryTest.directoryFiltersAndReturnsFromPublisherDetail`,
   `PublisherDirectoryTest.managementSearchCombinesWithSubscriptionFilter`.
5. No subscriptions, no search match, loading and load failure remain distinct.
   Selecting `구독` as a guest causes no auth action. Pending/errors belong only
   to their publisher; failed cancellation preserves its row, successful final
   cancellation reaches the empty state. Tested by:
   `PublisherDirectoryTest.emptySubscriptionsAndConfirmedCancellationStayInPlace`,
   `PortalNavigationInstrumentedTest.subscriptionProgressAndErrorsBelongOnlyToTheirPublisher`.
6. The restrained segmented control, list spacing and type use existing light
   and dark themes. Tested by: `PublisherDirectoryTest.directoryControlsFitBothThemes`.
   Tip: inspect both screens on the connected phone at enlarged font size;
   automated semantics and host renderings do not establish every device layout.

7. In News → `언론사`, entering a trimmed, case-insensitive name fragment
   filters within the selected mode from one character. Entering an unmatched
   query gives the search-empty state, and clearing restores the directory.
   A publisher detail round trip retains the query. The separate article search
   and subscription callbacks are unchanged.
   Tested by: `PublisherDirectoryTest.directorySearchCombinesWithFilterAndPersistsThroughPublisherDetail`.

## Edge cases and undefined behavior

- No custom pronunciation mapping for English acronyms; they follow Korean names.
- Historical identical timestamps cannot reconstruct an unknown past tap order;
  ties are explicitly stable by name/code. New individual actions retain FIFO.
- Search does not mutate the subscription set or discard the selected mode.
- Concurrent clients keep existing atomic last-committed full-set semantics.
- Live providers, credentials and production account writes stay outside tests.
