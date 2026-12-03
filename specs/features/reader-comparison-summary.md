# Reader comparison points (Android)

| Field | Value |
| --- | --- |
| Status | Retired — top entry removed by user decision on 2026-12-01 |
| Owner | Reader feature owner |
| Clients | Android only |
| Iteration | 4 |
| Supplements | [`../ui/news-app-v1-ui.md`](../ui/news-app-v1-ui.md) §6 (annotation dock and comparison sheet) |
| Test specification | [`../testing/reader-comparison-summary.spec.md`](../testing/reader-comparison-summary.spec.md) |

## Current Reader behavior

The former `비교 포인트` preview above the article title is removed. Publisher
metadata leads directly into the existing title spacing, title and article
content. Do not leave an empty card, placeholder, extra section spacing or a
replacement comparison list, including when analysis arrives after the article.

Comparison entry remains in the fixed annotation dock. Tapping a highlighted
expression selects its dock explanation and opens the existing
`같은 내용을 다른 기사에서는` sheet when comparison evidence exists.
Tapping the dock remains an alternate entry to the same sheet. Its comparison
presentation and publisher paging follow
[`news-app-v1-ui.md`](../ui/news-app-v1-ui.md) §6.3; `이 기사 읽기`,
target Reader focus and Back behavior remain unchanged.

The 118 dp dock, scroll-driven selection, tap acknowledgement, haptics,
analysis toggle, tutorial, economic lens and stored comparison evidence retain
their existing contracts. This removes Android presentation only; there is no
database, analysis API, ingestion or Web change.

The section's old two-point selection/rendering helpers and their obsolete
tests are retired with it. The first non-blank comparison-marker helper remains
part of the annotation dock and is still tested there. Removal and preservation
regressions are specified in the linked test document.
