# Home briefing data

Source: [Home utility contract](../features/home-briefing-data.md).
Precondition: recorded provider fixtures, fake clocks and controllable reads;
no live network, keys or production data in deterministic CI.

1. Weather maps all supported WMO code groups, validates finite temperatures,
   minimum/maximum order and provider time, and performs no database access or
   credential forwarding. Tested by:
   `tests.test_home_utilities.HomeWeatherTests.test_weather_code_partitions_and_unknown_values`,
   `tests.test_home_utilities.HomeWeatherTests.test_public_weather_preserves_provider_values_and_has_shared_freshness`.
2. Malformed/missing data, timeouts, upstream errors, unsupported codes and
   unknown parameters cannot become successful zero/mock values. Success has
   15-minute shared freshness; failures are non-cacheable. Tested by:
   `tests.test_home_utilities.HomeWeatherTests.test_weather_rejects_bad_numbers_missing_data_and_provider_failures`,
   `tests.test_home_utilities.HomeWeatherTests.test_weather_unknown_query_and_unsupported_method_do_not_fetch`.
3. Markets verify exact instrument identity, signs and effective trade dates,
   preserve reference FX, and reject invalid prices or undated quotes. Tested by:
   `tests.test_home_utilities.HomeMarketsTests.test_exact_instrument_sign_reference_fx_and_trade_time_are_preserved`,
   `tests.test_home_utilities.HomeMarketsTests.test_wrong_symbol_bad_price_or_undated_quote_never_becomes_zero`.
4. Four fixed concurrent reads permit partial success without retries; all-failed
   reads return non-cacheable 503. Unknown parameters do not fetch upstream and
   successful responses have five-minute shared freshness. Tested by:
   `tests.test_home_utilities.HomeMarketsTests.test_fixed_bounded_requests_allow_partial_results_without_retrying`,
   `tests.test_home_utilities.HomeMarketsTests.test_public_markets_cache_errors_and_filter_rejection`.
5. Android sends public requests and rejects invalid types, dates, duplicated
   instrument IDs and unknown weather conditions. Tested by:
   `NewsApiClientTest.utilityReadsArePublicAndKeepProviderTimestampsAndNumericDirection`,
   `NewsApiClientTest.malformedUtilityValuesCannotRenderAsSuccessfulQuotes`.
6. In-flight reads coalesce; 5/15-minute freshness boundaries and manual refresh
   are honored. Refresh failure retains the last success, cold failure stays
   empty, and automatic retry waits one minute. Tested by:
   `HomeUtilityTest.requestsCoalesceAndEachUtilityHonorsItsFreshnessAndManualRefresh`,
   `HomeUtilityTest.failuresKeepLastSuccessAndBackOffWithoutInventingColdValues`.
7. Correct instruments populate the fixed cards; missing values remain `—`.
   Direction uses numeric sign including zero; temperature rounding is display
   only. Tested by:
   `HomeBriefingTest.actualQuotesKeepTheirInstrumentAndUnavailableCardsDoNotUseDemoNumbers`,
   `HomeBriefingTest.marketDirectionFollowsNumericChangeIncludingZero`,
   `HomeBriefingTest.changeLabelPreservesSignAndNormalizesNegativeZero`.
8. The four weather conditions render in both app modes, and source actions
   still open the correct provider after the visual refresh. Cold placeholders
   stay non-clickable instead of looking like live values. Tested by:
   `HomeUtilityCardsTest.appearanceAndWeatherArtworkKeepValuesAndSourceActionsIntact`.
9. Card appearance and Home navigation remain usable on the installed app;
   production endpoints supply actual dated values.
   Tip: record live endpoint and installed-phone checks separately after deployment.

Undefined: contracted quote latency, executable prices, arbitrary symbols,
commercial provider entitlement and persistent offline utility history.
