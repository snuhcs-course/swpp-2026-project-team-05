# Telemetry (Android)

| Field | Value |
| --- | --- |
| Status | Implemented conditionally on Firebase configuration; formal intent review not recorded |
| Owner | Android |
| Clients | Android only |
| Services | Firebase Analytics (GA4), Firebase Crashlytics, Firebase Performance Monitoring |

## Purpose

Measure how the app behaves for real readers during alpha and beta testing: whether it stays up (crashes, ANRs),
how fast it answers (app start, requests, the analysis on screen), which features readers use, and whether they
finish the tasks of the user stories. The data answers the golden-signal and HEART questions of the beta readiness
report (Week 11-2 "Alpha, Beta, and Release"; Tutorial 09) without recording who the reader is or what they read or
typed.

## Setup

- Firebase starts only when the build has `android/app/google-services.json`. The Gradle file applies the
  `com.google.gms.google-services`, `com.google.firebase.crashlytics` and `com.google.firebase.firebase-perf` plugins
  only when that file exists. The team's file is kept in git (course project, decided 2026-12-06),
  so builds include the team Firebase configuration. Configuration or a passing build does not establish
  dashboard receipt; that requires separate device/console evidence. A build without the file runs with
  telemetry off (`Telemetry.None`).
- Debug builds disable Firebase Performance bytecode instrumentation to keep JVM tests independent of
  Android network runtime classes (#174). Release keeps that instrumentation. Explicit event/trace hooks
  remain separate; do not infer release HTTP-trace delivery from debug/JVM test success.
- Release builds require the existing ONE Store signing material outside git. Set
  `-PframelessSigning=/private/path/keystore.properties` (storeFile relative to that file),
  or use the ignored local.properties entry. Missing release signing fails clearly;
  debug/CI tests require no release key. See `release-signing-hardening.md`.
- The Firebase project registers the Android package that is installed (`com.swpp.team5.frameless`, and any test
  package such as `com.swpp.team5.frameless.v7`). Crashlytics and Performance Monitoring are turned on in the Firebase
  console.
- Debug view on a test device: `adb shell setprop debug.firebase.analytics.app <package>`, then Firebase Console →
  Analytics → DebugView.

The event vocabulary still follows the original `NewsRoute` model: Home, News
and MY share the `feed` route code, so this instrumentation does not distinguish
the new root tabs. `category_select` is emitted by the existing category handler;
the portal's `selectNewsSection` does not yet emit it. These are coverage limits,
not evidence of zero use of those destinations. Link-analysis events describe
compatibility code; that flow has no ordinary-user navigation entry.

## Stability

| Signal | Source | What is kept |
| --- | --- | --- |
| Crash | Crashlytics, automatic | every fatal crash with its stack trace, the app version, and the custom keys `screen` (feed, saved, reader) and `where` |
| ANR | Crashlytics, automatic (Android 11 and later) | every "App Not Responding" exit with its main-thread trace |
| Handled failure | `Telemetry.recordError` | a non-fatal report for a failed request whose code is not `NETWORK_ERROR` (a lost connection is expected, not a defect); `where` is feed, search, article, analysis or save |

## Responsiveness

| Signal | Source | What is kept |
| --- | --- | --- |
| App start | Performance Monitoring, automatic | cold start time (`_app_start`) |
| Request time | Performance Monitoring, automatic | response time, size and status of every HTTP request to the API (feed, article, analysis, search, save) |
| Analysis on screen | custom trace `analysis_display` | from opening an article to its analysis shown; attribute `result`: cache, network, error. The same time in milliseconds is the `ms` parameter of `analysis_view` |

## Events

| Event | When | Parameters |
| --- | --- | --- |
| `screen_view` | the main route changes | `screen_name`: feed, saved, reader |
| `category_select` | a feed category is chosen | `category`: POLITICS, SOCIETY, ECONOMY |
| `search_submit` | a search query becomes active | — |
| `search_result` | the All results of a search have loaded | `results`: 0, 1-5, 6-20, 21+ |
| `article_open` | an article opens in the Reader | `source`: feed, search, saved, link, comparison, related, reader |
| `analysis_view` | an article's analysis has loaded | `findings`, `with_comparison` (counts), `economic` (flag), `publisher` (publisher code), `ms` |
| `comparison_open` | the comparison sheet opens for a finding | `pages` (count) |
| `comparison_page` | the reader moves to a later page of a comparison | `page`, `pages` |
| `original_open` | Historical event only; current Android has no external-original action | `from`: reader, comparison |
| `economic_card_view` | an economy article's lens card is shown | `stance`: FAVOR, AGAINST, CONCERN, OPTIMISM, NEUTRAL, NONE |
| `other_outlet_open` | an article is opened from the other-outlets table | — |
| `save_toggle` | saving or removing succeeds | `saved` (flag) |
| `analysis_toggle` | the 표현 분석 switch changes | `enabled` (flag) |
| `offline_mode` | a screen switches to offline reading after a lost connection | `where`: feed, saved, reader; `saved`: 0, 1-5, 6-20, 21+ |
| `problem_report_open` | MY → 문제 신고 is tapped (specs/features/problem-report.md) | `mail_app` (flag: a mail app opened) |
| `link_analysis_result` | a link analysis ends | `result`: invalid, opened, error, cancelled; `code` (server error code); `seconds` |
| `tutorial_intro_done`, `tutorial_replay` | the intro is finished, or replayed from the feed | — |
| `api_error` | a request fails | `where`: feed, search, article, analysis, save; `code` (error code) |

## Privacy

Every parameter is a fixed code, a count or a count bucket, a duration, a flag, or a publisher code. No account id,
user name, e-mail, search text, pasted link, article id, title or body is recorded, and no user id is set on Firebase
or Crashlytics. Crash reports carry only the stack trace, the device model, the app version and the two custom keys.

## Measures

Targets and metrics follow the Goals → Signals → Metrics method (Rodden, Hutchinson & Fu, CHI 2010) and Android
vitals (crash 1.09%, ANR 0.47% of daily users). With few testers the beta reports counts with their exposure in
user-days and triages every crash, instead of claiming a rate (Week 11-2, "What Zero Crashes Can Prove").

| Area | Metric | Events | Target |
| --- | --- | --- | --- |
| Stability | crashes and ANRs, each with affected users and user-days | Crashlytics | every crash triaged; ANR below 1% of user-days |
| Responsiveness | p50 / p95 app start, request time, analysis on screen | Performance Monitoring, `analysis_display` | app start below 1.5 s |
| Errors | failed requests by `where` and `code` | `api_error`, non-fatal reports | — |
| Feature usage | uses per feature per active user | all events above | — |

### Tasks of the user stories

| User story | Completion | Time on task | Errors |
| --- | --- | --- | --- |
| See how other outlets wrote the same content | sessions with `comparison_open` after `article_open` ÷ sessions with `article_open` | seconds from `article_open` to `comparison_open` | `api_error` where analysis |
| Check the source article (historical builds only) | `original_open` (from comparison) ÷ `comparison_open` | seconds from `comparison_open` to `original_open` | — |
| Find an article by search | sessions with `article_open` (source search) after `search_submit` ÷ sessions with `search_submit` | seconds from `search_submit` to that `article_open` | `search_result` 0, `api_error` where search |
| Save an article | `save_toggle` ÷ (`save_toggle` + `api_error` where save) | — | `api_error` where save |

### Metrics that show what is particular to FrameLESS

| Metric | Computation | What it shows |
| --- | --- | --- |
| Comparison engagement | `comparison_open` ÷ `article_open` | readers look at how other outlets wrote it, not only at the article |
| Comparison depth | `comparison_page` per `comparison_open` | readers go past the first compared outlet |
| Outlet diversity | distinct `analysis_view.publisher` per user per day | reading is not confined to one outlet |
| Source checking (historical builds only) | `original_open` (from comparison) ÷ `comparison_open` | not a current Android release metric |
| Economic lens use | `economic_card_view`, `other_outlet_open` | readers use the stance summary and the other-outlets table |

## Verification before the alpha

Each key event, a test crash (MY → 테스트 크래시, shown only in debug builds; reopen the app so the report is sent)
and the `analysis_display` trace are seen once in DebugView or
the Firebase dashboards on a test device, with screenshots kept as evidence (Week 11-2 alpha exit criteria: "Every key
event arrives in the dashboard").

## Backend

The API runs as Vercel serverless functions, so each request starts a fresh function and there is no long-running
server process to restart or fail over (Tutorial 09's Gunicorn and nginx failover does not apply). Function duration
and 5xx errors are read from the Vercel logs.

Tested by: `NewsViewModelTest` (`browsingRecordsCategorySearchAndWhereAnArticleWasOpenedFrom`,
`linkAnalysisRecordsTheOutcomeButNeverTheLink`, `savingAndTheAnalysisToggleRecordOnlyTheirNewState`,
`analysisViewCarriesThePublisherAndTheTimeAndStopsItsTrace`, `searchRecordsOnlyACoarseResultCount`,
`failuresReportCrashesExceptLostConnectionsAndOfflineIsRecordedOnce`).
