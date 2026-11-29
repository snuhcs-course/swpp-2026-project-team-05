# Home weather and market data

Status: Plan; not implemented. Current Home cards still use presentation fixtures.
Reviewed scope: 2026-11-30 — replace mock values with current external data;
automatically updated delayed market quotes are acceptable. Keep the existing
compact native cards and SVG artwork. No paid subscription is authorized.

## Delivery plan

1. Connect weather first using Open-Meteo's keyless, non-commercial endpoint.
   Keep the current Seoul location initially; GPS permission and location search
   are a separate feature. Request current temperature, weather code and today's
   minimum/maximum in `Asia/Seoul`. Map all supported codes to the existing icon
   family, with a neutral unknown state. These are model-derived current
   conditions, not a promise of live station observations. Include attribution.
2. Prove market-provider coverage before implementing the market adapter. The
   exact instruments are KOSPI, USD/KRW, Nasdaq Composite and S&P 500; do not
   substitute KOSPI 200, Nasdaq 100, an ETF or futures while retaining the old
   label. One successful sample response is insufficient: confirm the free
   allowance, update delay and permission to display each instrument to app users.
3. Use one small server adapter per chosen provider, returning only the fields
   the cards need. Avoid a generic market-data framework, broker trading flows,
   scraping, chart histories and streaming connections.
4. Feed the existing Android components through ordinary loading state. Fetch
   independently of news, retain successful values during refresh and never
   silently replace a failed live request with mock numbers.

## Provider findings and unresolved choice

Checked against the providers' official documentation on 2026-11-30:

| Candidate | Finding | Decision |
| --- | --- | --- |
| [Open-Meteo](https://open-meteo.com/en/pricing), [API fields](https://open-meteo.com/en/docs) | Free endpoint supports non-commercial use with a 10,000-call daily limit and no uptime guarantee | Recommended for this course project's weather; a later commercial release needs a separate terms review |
| [Frankfurter](https://frankfurter.dev/) | Keyless reference FX rates; sources publish once or a few times daily | Optional USD/KRW reference-rate fallback, clearly identified as a reference rate; not an intraday spot-price replacement |
| [Twelve Data](https://twelvedata.com/pricing) | Individual Basic has 800 daily credits and is not a public app-display license | Do not assume a free key permits the existing public cards |
| [Financial Services Commission index API](https://www.data.go.kr/data/15094807/openapi.do?recommendDataYn=Y) | Daily data, normally available after 13:00 on the following business day; redistribution restrictions are explicit | Not the default intraday/delayed quote source |
| [TradingView widgets](https://www.tradingview.com/widget/), [data FAQ](https://www.tradingview.com/widget-docs/faq/data/) | Free branded display widgets; quote export/data API is not offered, and market delays vary | A possible separate embedded UI, not a source to extract into native cards. Current [Asia/Pacific coverage](https://www.tradingview.com/widget-docs/markets/asia-pacific/) does not establish KRX support |

**Market supplier remains unselected.** Accepting delayed quotes resolves the
latency requirement, not instrument coverage or public display permission. Before
market implementation, finish a four-instrument provider check and record its
actual allowance and delay. If no suitable free native-data feed covers all four,
present the concrete missing instrument/cost or embedded-widget tradeoff to the
user; do not sign up for a paid trial or invent a working free integration.

## Minimal backend and cache shape

- Propose two independent public GET resources: weather by a bounded city code,
  and a single market snapshot containing the fixed instrument set. Keep them
  separate so a weather/location refresh does not repeat market requests.
- Use the existing Vercel CDN for shared public responses: initial freshness
  targets are 15 minutes for weather and five minutes for delayed market data,
  subject to the chosen supplier's allowance. A 24-hour five-minute cycle costs
  up to 288 requests per provider resource per cache location before retries;
  per-symbol billing and multi-region caches must be counted separately.
- The client sends no bearer token or user identifier for these public utility
  requests. Include the city in the cache key. Keep any provider key only in
  Vercel environment variables. Do not rely on serverless process memory as the
  shared cache, or add a database table, Redis, cron or a queue for this slice.
- Normalize numeric value, unit, previous-close change/percentage, provider
  timestamp, market/session state and delay information. Keep timestamps per
  instrument; server fetch time must not pretend an old close is a fresh trade.
- Home entry, foreground return and pull-to-refresh may revalidate an expired
  client snapshot; share in-flight requests and honor the server/provider cache.
  Do not add background polling while the app or Home is hidden.

## UI and failure rules

- Preserve card dimensions, icons and light/dark styling. Positive changes use
  red/up, negative blue/down and zero neutral. Derive direction from numbers.
- A closed market retains its last completed quote and actual date. Compare
  against the provider's previous trading close, not the previous calendar day.
  Show delayed/reference status and source unobtrusively where relevant; do not
  imply immediate execution prices.
- Keep the last successful on-screen snapshot during transient failures, with
  its original timestamp. Cold-start failure shows unavailable values, not mock
  data or zero. A failed instrument must not blank weather or the news feed.
- Reuse normal HTTP/client caching only; permanent offline weather/quote history
  and guaranteed offline photos are outside this feature.

## Checks before implementation handoff

Use recorded provider fixtures, a fake clock and timeouts/429/malformed/partial
responses in CI. Cover all weather-code groups, zero/missing/negative changes,
closed markets and time zones, source timestamps, cache reuse and independent
news loading. Never contact a live provider or use real credentials in CI.
Record a separate live sample for every selected instrument before calling the
integration complete. No such implementation or live-provider pass is claimed
by this plan.
