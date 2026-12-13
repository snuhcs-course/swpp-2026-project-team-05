# Web news parity regression map

Source: [merged Web presentation](../features/web-news-parity.md), PRs
#185–#188/#193–#194. Reconciled 2026-12-13; no new acceptance threshold.

## Intent and preconditions

Use mocked API responses and isolated browser preferences. Cover public and
signed-in sessions, stale/current hashes, empty/missing analysis, economic/frame
fallbacks, photo odd/even boundaries, search scope, failed writes and narrow
screen selection. Keep live credentials, publisher pages and model calls out.

## Postconditions

- Discovery requests story pages; photo pairs and lone-photo headlines retain
  all articles. Tested by:
  `web/src/pages/FeedPage.test.tsx > lists the section's stories as photo cards and headlines with their outlet count`,
  `web/src/pages/FeedPage.test.tsx > pairs pictured stories into photo rows and keeps the rest (and an odd one out) as headlines`.
- Mixed/section navigation and subscription selection stay separate from
  corpus-wide search. Tested by:
  `web/src/pages/FeedPage.test.tsx > offers 전체 뉴스 and each section as tabs, and asks for every section when none is chosen`,
  `web/src/pages/FeedPage.test.tsx > searches the full corpus even when 구독 is selected`.
- Briefing renders weather, quotes and trends without replacing the feed.
  Tested by: `web/src/pages/FeedPage.test.tsx > shows the app briefing beside the feed: weather, KOSPI and the other quotes, and the top trends`.
- Stale findings do not mark another article revision. Verified formatting
  retains finding selection. Tested by:
  `web/src/pages/ArticlePage.test.tsx > does not show findings from another version of the article body`,
  `web/src/pages/ArticlePage.test.tsx > formats confirmed summaries and captions without losing finding actions`.
- Peer selection opens its own context; changing the finding resets the detail.
  Tested by: `web/src/pages/ArticlePage.test.tsx > lists the other outlets' wordings, opens one in place and steps through the findings`.
- Analysis off hides marker targets, leaving body text intact. Narrow-screen
  marker selection opens and closes the selected comparison sheet. Tested by:
  `web/src/pages/ArticlePage.test.tsx > hides the highlights when the analysis is turned off`,
  `web/src/pages/ArticlePage.test.tsx > opens the comparison as a closable sheet when a phrase is tapped on a phone`.
- Frame/economic content remains on top without the retired below-body tables.
  A view card nests its economic lens; a missing lens adds no section. Tested by:
  `web/src/pages/ArticlePage.test.tsx > shows the event and this article's frame on top, with no issue table at the bottom`,
  `web/src/pages/ArticlePage.test.tsx > keeps the economic lens on top for an economy article, with no issue table`,
  `web/src/pages/ArticlePage.test.tsx > shows the view card on top and the economic lens inside it when the economy article has one`,
  `web/src/pages/ArticlePage.test.tsx > shows no economic lens for an article without one`.
- Comparison navigation opens the exact target and returns to the source.
  Tested by: `web/src/pages/ArticlePage.test.tsx > opens a comparison target in Reader context and returns to its source`.
- Reactions render counts and toggle the signed-in reader's own selection.
  Tested by: `web/src/pages/ArticlePage.test.tsx > shows the reaction counts after the body and toggles the reader's reaction`.
- Google browser sign-in exchanges a nonce-bound ID token and challenge.
  Failed registration is not silently replayed; resend preserves its destination.
  Tested by:
  `web/src/pages/LoginPage.test.tsx > binds the ID token to the server nonce and signs in with the challenge`,
  `web/src/pages/LoginPage.test.tsx > does not replay a registration whose response was lost`,
  `web/src/pages/LoginPage.test.tsx > resends only on request, replaces the proof and preserves the destination`.
- First-visit onboarding, coach replay, preference persistence, qualified-read
  cancellation and publisher-directory search need dedicated component or
  browser assertions beyond the current feed/Reader smoke coverage.
  Tip: add isolated preference, timer and route-transition tests; do not infer
  their coverage from theme unit tests or a passing build.

## Undefined behavior and limits

Web does not inherit Android-only gesture/haptic/dock pixel requirements.
Physical-device appearance, live Google/mail operation and Firebase receipt are
separate evidence. This map records existing oracles, not new execution results.
