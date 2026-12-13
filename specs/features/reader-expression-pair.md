# Reader expression evidence compatibility

Status: the paired-panel layout is superseded by the user-approved editorial
Reader decisions merged in PRs #159 and #176–#182. Reconciled 2026-12-13.

The current Android contract is [Editorial Reader analysis](reader-editorial-ui.md).
It uses a static current-article reference, equally indented peer rows, initially
collapsed details and a fixed-height sheet. It does not render the former paired
card, timeline, shared-wording publisher selector or numeric pager.

## Retained data-helper boundary

The existing expression-pair helper is compatibility code, not a requirement to
restore the old UI. It selects the source finding's exact marker/sentence and
first BODY comparison evidence (otherwise first evidence of any scope). Missing
phrases return no pair. Context is a verbatim window, not generated prose.
See [helper verification](../testing/reader-expression-pair.spec.md).

Stored findings, offsets, article identity and comparison navigation remain
unchanged. Historical panel layouts remain available in Git history; their
removed UI assertions are not current release acceptance criteria.
