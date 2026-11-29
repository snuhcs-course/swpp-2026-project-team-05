# Home weather and market data

Reviewed scope: 2026-11-30. Replace fixed Android Home utility values with
automatically refreshed weather and delayed quotes. No paid subscription,
location permission, trading feature or additional infrastructure is needed.

## Public resources

- `GET /api/v1/weather` returns Seoul's current model-derived conditions from
  Open-Meteo: `city`, finite Celsius `temperature`, `minimum`, `maximum`,
  `condition` (`CLEAR`, `CLOUDY`, `RAIN`, `SNOW`) and offset-aware `observed_at`.
  Coordinates and fields are fixed server-side; minimum cannot exceed maximum.
- `GET /api/v1/markets` returns `items` with fixed IDs `KOSPI`, `USD_KRW`,
  `NASDAQ` (Nasdaq Composite, not Nasdaq 100) and `SP500`. Each item has a positive
  finite `value`, signed `change` and `change_percent`, offset-aware provider
  `observed_at`, and boolean `is_closed`. A failed instrument is omitted;
  successful instruments remain available. If all fail, return 503.
- Both resources are account-independent. Send no bearer token, guest ID or
  account data upstream. No database access, client-selected URL, arbitrary
  symbol or query parameter is accepted. Reject unknown parameters before any
  upstream request. Errors use `no-store`; provider failures include
  `Retry-After: 60` and `WEATHER_UNAVAILABLE` or `MARKETS_UNAVAILABLE`.
- Weather success uses `max-age=60, s-maxage=900,
  stale-while-revalidate=900`; markets use 60/300/300 seconds respectively.
  The existing Vercel CDN owns shared caching. Do not add Redis, tables, cron,
  queues, server-process caches or provider retries.

## Providers and interpretation

- Weather uses the [Open-Meteo forecast API](https://open-meteo.com/en/docs),
  `Asia/Seoul`, one forecast day, current temperature/weather code and daily
  extremes. The keyless free endpoint is intended for this non-commercial
  course project; its [terms and allowance](https://open-meteo.com/en/pricing)
  need review before a commercial release. This is not a station-observation SLA.
- Markets use Naver Finance's public web JSON, centralized in
  `server/markets.py`: `m.stock.naver.com/api/index/KOSPI/basic`,
  `api.stock.naver.com/index/.IXIC/basic`, `index/.INX/basic`, and
  `marketindex/exchange/FX_USDKRW`. Verify exact provider identifiers before
  accepting a quote. Four bounded concurrent requests use short timeouts and
  no redirect following. A provider's 429 does not trigger retries.
- The user explicitly selected this free public lookup with maintenance if the
  endpoint changes. It is not a contracted developer API, guaranteed update
  interval or assertion of a redistribution licence. No provider key is needed.
  USD/KRW is a Hana Bank reference/noticed rate, not an executable spot quote.
- Preserve each provider's effective date and timezone. A weekend/closed market
  keeps its last quote; fetching it today must not relabel it as today's trade.
  Compare against the provider's previous close, not a calendar-day calculation.

## Android behavior

- News, weather and markets load independently. Home entry, foreground return
  and pull-to-refresh can load utilities. No polling runs while Home is hidden.
- One client controller per resource coalesces in-flight reads, reuses successful
  weather for 15 minutes and markets for five, and backs off automatic failures
  for one minute. Manual refresh bypasses client freshness, not the CDN cache.
- Retain the last successful on-screen value on refresh failure. A cold failure
  or missing instrument shows `—`, never fixed demo prices or fabricated zeroes.
  Offline Home does not present utilities as current data. No persistent utility
  history is added.
- Use a consistent 164×112dp horizontal card rhythm with explicit text line
  heights. Weather uses a restrained sky/slate surface, a large temperature and
  original multicolor SVG illustration; markets use neutral surfaces, tabular
  prices and quiet source labels. Share the original SVG geometry with Android
  VectorDrawables; no bitmap dependency, fabricated sparkline or constant motion.
  Reference: [Apple's glanceable widget hierarchy](https://developer.apple.com/design/human-interface-guidelines/widgets).
  This is an in-app information strip, not a platform widget or copied template.
  Weather codes select
  clear/cloudy/rain/snow; unknown codes fail validation. Positive changes use
  red/up, negative blue/down, and zero neutral. Round only for display.
- Keep provider names and reference-rate terminology out of the compact card
  face. Weather's adjacent information affordance opens an attribution dialog
  with Open-Meteo and CC BY 4.0 links, plus the display-rounding note. Market
  cards link to their matching Naver page. Preserve quote date/session and
  USD/KRW's reference-rate meaning in accessibility semantics without adding
  an extra explanatory block to Home.

Behavioral oracles: [Home briefing data](../testing/home-briefing-data.spec.md).
CI uses recorded responses and fake clocks; live provider/device checks are
recorded separately and do not imply a provider uptime guarantee.
