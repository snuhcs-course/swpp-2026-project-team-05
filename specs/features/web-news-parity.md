# Web news and Reader presentation

Baseline: merged Web work #185–#188 and #193–#194. Reconciled against main
`36d6dfbd` on 2026-12-13. This records the shipped presentation changes; it does
not change API, database, analysis semantics or Android behavior.

## Discovery and account boundaries

- Ordinary mixed/category discovery uses `/api/v1/stories`, with `전체 뉴스`,
  publisher browsing, politics, society and economy navigation. Search remains
  article-based across title, publisher and body, independent of the selected
  subscription scope. Publisher lists and Saved are article-based too.
- Photo rows use complete pairs; odd candidates remain headlines. The old
  six-example article-feed promotion is retired from the Web feed.
- The feed includes public briefing/trends, highlights and subscribed-publisher
  content. These reads have separate loading/failure boundaries.
- Web keeps its own route shell (`뉴스`, `저장`, `MY`) and Login route. It does
  not promise Android's contextual auth sheet or guest Saved destination.
- Email verification/recovery and Google browser sign-in use the existing
  challenge/session API. Kakao's native SDK remains Android-only. Provider
  setup and real mail delivery are separate operational checks.
- Theme (`system`/`light`/`dark`), default analysis visibility and tutorial flags
  are browser-local. First-visit onboarding and first-article coaching exist on
  Web independently of Android; they do not create server tutorial state.

## Reader

- Article and analysis load independently. Findings are suppressed if their
  content hash does not match the loaded article. Stored body-formatting ranges
  style summaries/captions without changing the underlying text or offsets.
- A Reader analysis toggle hides marker styling; it does not rewrite the body.
  Desktop shows comparison content in a right rail. On narrow screens, selecting
  a phrase opens a closable comparison sheet for that finding.
- The current source is identified separately from peer rows. Other publishers
  open their own evidence/context and pair explanation inline; previous/next
  expression actions change the finding and reset the open peer. There is no
  publisher-tab selector or numeric publisher pager.
- Internal article reading retains the source return path and transient evidence
  marker. Web's ordinary Reader still has a canonical-source external action;
  Android's removal must not be generalized to Web.
- A view card shows the stored article perspective and discloses other coverage;
  a coexisting economic lens is nested in it. Without a view card, an economic
  lens or frame remains visible. The former below-body issue/economic tables
  are removed from Web presentation; API data remains available.
- The five reaction choices below the body use the shared authenticated API.
  Qualified reads use the existing recent-read endpoint. Neither feature means
  Web events are wired to Android's Firebase instrumentation.

## Verification limits

[Web regression specification](../testing/web-news-parity.spec.md) maps existing
component checks and explicit gaps. Component mocks do not establish deployed
provider sign-in, real telemetry delivery, native gesture parity or visual fidelity.
