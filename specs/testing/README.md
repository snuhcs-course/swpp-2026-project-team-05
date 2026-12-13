# Behavioral test specifications

This directory turns reviewed product intent into stable test oracles. It sits
between the product specifications in the sibling `product/`, `ui/`, and
`features/` directories and executable tests.

## When a specification is required

Create or update one for behavior that is externally visible, stateful,
security-sensitive, ambiguous, expensive to regress, or shared across clients.
Do not create a document for every helper function or mechanical refactor.

## Lifecycle

1. **Draft** — an author or agent records intended behavior and proposed cases.
2. **Intent-reviewed** — a team member confirms the behavior, boundaries, and
   undefined cases. This is the point at which the text becomes a test oracle.
3. **Implemented** — every postcondition names an executable test or a visible
   `Tip` gap. CI runs the relevant automated checks.
4. **Superseded** — a new reviewed specification replaces the behavior. Keep the
   old file or Git history; do not rewrite prior evaluation results.

Use `TEMPLATE.spec.md` for new behavioral units. Put the feature name in the file
name, for example `article-search.spec.md`.

## Traceability rule

Every postcondition ends in one of these forms:

- `Tested by: package.Class.test_name`
- `Tip: add an integration test that ...`

`Tested by` means the named test asserts that exact oracle. A test that merely
executes the same file is not enough. `Tip` is an honest, reviewable gap and must
not be converted into a passing claim.

## Different documents, different jobs

- `specs/product/`, `specs/ui/`, and `specs/features/` define product and public
  contracts.
- `specs/testing/*.spec.md` defines executable oracles and coverage gaps.
- `docs/testing-documentation.md` records the team strategy and measured results.
- CI logs and coverage artifacts are evidence for one revision, not permanent
  product requirements.

Acceptance criteria and any team-approved editorial review set are versioned
separately from ordinary unit-test refactors. Once formally frozen for an
iteration, cases are added through a dated revision and are never silently
removed or edited.

`acceptance-v1.spec.md` remains the frozen Iteration 3 plan. Product changes
that intentionally replace one of its assumptions belong in a new version such
as `acceptance-v2.spec.md`, preserving the old plan as historical evidence.

The existing `acceptance-v2.spec.md` is an unfrozen 2026-11-14 supplement, not
the later five-story Iteration 4 UAT sheet or a passing current-portal run.
Use current feature oracles when preparing the next reviewed acceptance revision.

`story-feed.spec.md` covers the topic-grouped discovery contract and explicitly
keeps search, publisher pages, and Saved article-based.

`article-images.spec.md` defines the revised multi-image placement oracles:
protected article/analysis data, atomic ordered-list registration, ordered detail
metadata, Reader text geometry and preserving Room cache behavior. The executable backend, decoder, migration and host Compose tests are linked
there alongside the remaining manual/device review gaps. `article-list-images.spec.md`
covers derived summary thumbnails, complete photo pairs followed by text
headlines, stable page boundaries, shared publisher previews and Saved's
optional right-hand thumbnails in saved order.
Live image collection remains a separate operator step.

`home-briefing-data.spec.md` covers public weather/delayed-market validation,
bounded requests, partial failures and independent client freshness.
`app-startup.spec.md` covers the native brand splash and saved appearance;
resource/platform host checks remain distinct from physical cold-launch review.

`realtime-trends.spec.md` records the readership-window, deduplication,
sparse-result, tie/movement, concurrency, retention, and Android lifecycle
oracles, exact automated test identifiers, and remaining verification gaps.

`article-reactions-and-home-highlights.spec.md` covers article reaction
ownership/counts, topic-level Issue selection, Breaking eligibility/expiry,
client isolation, and performance/deployment checks. Exact test identifiers and
verification evidence are recorded alongside remaining `Tip` coverage gaps.

`demo-activity.spec.md` covers the explicitly requested, repeatable shared-dataset
demo seed and its ordinary-account isolation, cleanup, and rollback boundaries.

`news-loading-cache.spec.md` covers cache reuse, viewer transitions, invalidation,
query shape and offline fallbacks. `account-security.spec.md` covers the deployed
Stage 1 credential/DB boundary; its Stage 2 section is a deferred proposal,
not implemented coverage. Current results and the unchanged iteration records
are kept in `docs/testing-documentation.md`.

## Current presentation and release references (2026-12-13)

- Android Reader: `features/reader-editorial-ui.md` and
  `testing/reader-editorial-ui.spec.md` (paths relative to `specs/`).
- Web story feed, Reader and account differences: `features/web-news-parity.md`
  and `testing/web-news-parity.spec.md`.
- Subscription name/FIFO ordering and search: `testing/publisher-directory.spec.md`.
- Production settings/readiness, deletion and signing:
  `testing/production-runtime.spec.md`, `testing/account-deletion.spec.md`,
  `features/release-signing-hardening.md`.

The old expression-pair layout and six-example feed promotion are superseded;
retained compatibility helpers do not prescribe current UI. Frozen acceptance
and dated execution records remain historical. Current test-reference mappings
are distinct from actual execution evidence; see the dated repository review in
`docs/spec-test-sync-20261213.md` (relative to the repository root).

`reader-text-size.spec.md` covers Reader/MY size controls, bounded preference
recovery, source-anchor reflow and exact highlight ranges with enlarged text.
