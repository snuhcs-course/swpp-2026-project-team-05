# Repository specification/test reconciliation — 2026-12-13

Base: main `36d6dfbd6c52d06571fad08dbf22e535a88cffe2`.
This is a documentation-only reconciliation against merged changes and existing
regression tests. It does not change product behavior, test thresholds, code,
DB contents or historical measurements. Wiki results are not copied here.

## Current contract ownership

| Area | Current feature / test specification | Reconciliation |
| --- | --- | --- |
| Android comparison UI (#159, #176–#183, #198) | [Editorial Reader](../specs/features/reader-editorial-ui.md), [regressions](../specs/testing/reader-editorial-ui.spec.md) | Static source explanation, equal peer rows, exact stored classification grouping, classification-only dividers, collapsed details and fixed sheet height replace the former paired panel/tab/pager descriptions. |
| Grounded compatibility helper | [Evidence helper](../specs/features/reader-expression-pair.md), [tests](../specs/testing/reader-expression-pair.spec.md) | Keep verbatim evidence-helper oracles without requiring a removed UI. No findings or classifications are generated here. |
| Web parity (#185–#188, #193–#194) | [Web presentation](../specs/features/web-news-parity.md), [regression map](../specs/testing/web-news-parity.spec.md) | Story discovery, photo/headline rows, analysis toggle, peer evidence, narrow-screen comparison sheet, local preferences, Google sign-in and reactions are distinguished from Android-only behavior. |
| Event/economic views | [Event](../specs/features/event-issue-view.md), [economic](../specs/features/economic-lens.md), their test specs | Removed Web below-body tables do not remove API projections. View-card/economic/frame fallbacks remain. |
| Search/subscriptions (#171, #197–#198) | [Feature](../specs/features/news-app-features.md), [search](../specs/testing/article-search.spec.md), [directory](../specs/testing/publisher-directory.spec.md) | Keep full eligible article search separate from local publisher-name search; name/FIFO ordering and one-row mutation state remain authoritative. Update renamed Web tests and expose missing assertions honestly. |
| Source/data maintenance | [Footer integrity](../specs/features/article-footer-integrity.md), [repair](../specs/testing/comparison-data-repair.spec.md) | Retain protected-text/offset boundaries. The old three-publisher page cap is no longer a current repair invariant; dated repair results remain historical. |
| Release/security (#184, #195) | [Deletion](../specs/testing/account-deletion.spec.md), [runtime](../specs/testing/production-runtime.spec.md), [signing](../specs/features/release-signing-hardening.md) | Index already implemented boundaries; retain signing/telemetry/operator limits rather than declaring production certification. |

## Verification in this review

- Web full suite: `npm test` — 51 tests in 11 files passed.
- Web lint: `npm run lint` — passed.
- Web production build: `npm run build` — passed.
- Markdown file links and current `Tested by` identifiers: checked separately
  after edits; identifiers refer to existing source, not inferred test execution.
- Backend focused checks: comparison repair + production runtime — 22 passed.
- Full SQLite backend: 594 discovered; 579 passed and 15 platform-specific
  cases skipped by their existing guards. No tests or skip rules were changed.
- Changed Markdown: 30 files, 188 current executable test references and 133
  local file links resolved; no conflict markers or trailing whitespace.
  Reference resolution is a source check, not a claim of Android execution.

Backend commands (repository root, Python 3.12 / Django 5.2.20):

```sh
FRAMELESS_USE_SQLITE=1 python manage.py test tests.test_comparison_repair tests.test_production_runtime --verbosity 1
FRAMELESS_USE_SQLITE=1 python manage.py test --verbosity 1
```

These Web checks run against local fixtures with no production credentials or
model calls. No Android source or executable test was changed; no new Android
build/device execution or new coverage measurement is claimed. Existing dated
release, UAT and coverage evidence is retained with its original scope.

The first optional backend check used a document-tools environment without
Django and stopped at import (`ModuleNotFoundError`). That setup failure is not
reported as a passing product test; the rerun uses the existing backend test
environment. Explicit Web one-character input, absent URL action, preference/
coach persistence, browser scroll geometry and live integrations remain gaps
where current tests do not assert them. No acceptance threshold is weakened.
