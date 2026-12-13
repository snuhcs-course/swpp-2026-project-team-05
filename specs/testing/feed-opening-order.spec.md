# Evaluation feed opening order test specification

| Field | Value |
| --- | --- |
| Status | Historical evaluation rule; superseded on current Android and Web discovery |
| Owner | Feed feature owner |
| Source requirements | [`../ui/news-app-v1-ui.md`](../ui/news-app-v1-ui.md) §4.1 |
| Last reviewed | 2026-11-03 |

## Scope

This records the earlier article-feed evaluation behavior. Current Android
Home/News uses the topic ordering in `story-feed.spec.md`; the Android test below
still exercises the retained legacy helper. Web switched to stories in #186;
current oracles are `story-feed.spec.md` and `web-news-parity.spec.md`.

During that evaluation, Web and Android quietly move six reviewed examples already
present in the loaded Latest page before the other rows. The backend, database,
search, Following feed, and cursor order remain unchanged.

### Non-goals

- Recommendation, personalization, a featured section, or fetching extra pages
  to find an example that is not already loaded.

## Preconditions

- The server response remains in its ordinary order.
- The active client feed is Latest with no search query.

## Postconditions

The former Web example-promotion and global-header-only layout checks are
superseded by the merged story-feed/tab design, not claimed as current coverage.
Their historical assertions remain in Git history. Current Web topic/photo rows
are checked by `FeedPage.test.tsx > lists the section's stories as photo cards and headlines with their outlet count`.

- [Unit] Android applies the same stable client-only ordering only to Latest and
  leaves search and Following unchanged.\
  Tested by: `com.swpp.team5.frameless.ui.viewmodel.NewsViewModelTest.reviewedExamplesLeadOnlyTheLatestFeed`


## Undefined behavior

- A reviewed example not present in the loaded pages is not moved or fetched.
- This temporary order is not an editorial ranking exposed to users.

## Human review checkpoint

- [x] The six titles and their order were explicitly selected.
- [x] No recommendation label or separate surface is introduced.
- [x] The temporary behavior is isolated to clients and regression-tested.
