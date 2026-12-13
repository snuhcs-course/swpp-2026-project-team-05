# Article footer integrity tests

Intent: remove confirmed page chrome before analysis and safely correct legacy
terminal contamination without changing editorial analysis. Source:
[feature specification](../features/article-footer-integrity.md).

Preconditions: exact stored title/body hashes; suffix recognition scoped to real
Naver news hosts and audited exact direct-publisher notices. Maintenance manifests identify article/hash/cut only. Offline
fixtures supply pages; deterministic tests never contact publishers or production.
Unknown layouts are intentionally left for review.

## Postconditions

- Complete copyright/section/comment/recommendation suffixes are removed; original
  prefix and Unicode coordinates remain exact, and cleanup is idempotent. Tested by:
  `tests.test_article_footer_integrity.FooterRecognitionTests.test_terminal_blocks_and_idempotence`.
- Inline copyright discussion, isolated controls, similar hosts, unknown trailing
  text and empty remaining articles are preserved. Tested by:
  `tests.test_article_footer_integrity.FooterRecognitionTests.test_ambiguous_or_nonterminal_text_is_preserved`.
- The Fact's terminal tip block also matches Naver article code `629`.
  The same text under another outlet, or preceding real story text, is preserved.
  Tested by: `tests.test_article_footer_integrity.FooterRecognitionTests.test_thefact_naver_tip_requires_correct_outlet_and_terminal_block`.
- Specialized, generic fallback and standalone CLI extraction share the rule before analysis.
  Tested by: `tests.test_article_footer_integrity.FooterRecognitionTests.test_both_extraction_paths_clean_before_analysis`.
- New contaminated manual imports fail atomically with guidance; identical legacy
  snapshots and ordinary immutability remain supported. Tested by:
  `tests.test_article_footer_integrity.FooterImportTests.test_manual_import_rejects_new_dirty_snapshot_without_rewriting_analysis`.
- Prepare and dry-run do not write. Apply backs up privately, preserves all other
  rows and changes only permitted fields; rollback restores the original snapshot.
  Detail/analysis hashes and exact spans remain consistent. Tested by:
  `tests.test_article_footer_integrity.FooterRepairTests.test_prepare_apply_api_integrity_idempotence_and_restore`.
- Stale/edited manifests, backup overwrite, malformed formatting, removed image
  positions or source/incoming/structured evidence reject the whole batch before
  writing. Tested by:
  `tests.test_article_footer_integrity.FooterRepairTests.test_unsafe_batch_is_atomic`.
- Rollback rejects changed corrected snapshots and preserves independent user data.
  Tested by:
  `tests.test_article_footer_integrity.FooterRepairTests.test_restore_rejects_intervening_source_change`.
- Recheck reported JTBC and all corrected articles through public detail/analysis
  APIs; record counts and exclusions separately. Tested by:
  `manual.footer-integrity.production-2026-12-06` below.

## Stored-data verification — 2026-12-06

`manual.footer-integrity.production-2026-12-06` (live maintenance; separate from CI):

- Audited all 1,365 stored articles. Corrected 43 confirmed terminal page/footer
  blocks, including the reported JTBC article
  `c14a1581-709f-4bc5-af21-e176e7080f8b`. Interview attribution requirements, poll
  disclosures, photo credits and ordinary reporting about copyright were retained.
- First rehearsed the complete 43-article correction on a consistent private data
  copy. Apply followed by checked rollback restored all seven tables exactly.
- Production corrections were applied in two backed-up transactions (41 + 2).
  Compared all fields/rows before and after: only the permitted article fields
  changed. All 119 publishers, 170 clusters, 1,640 propositions, 2,116 findings,
  6,310 comparisons and 132 images were preserved. Article IDs, feed exposure,
  analysis explanations/categories/groups and source coordinates did not change.
- Public API verification passed for all 35 visible corrected articles: exact
  corrected body, title/body hash, matching analysis source hash, source/comparison
  spans and image boundaries. The other eight corrected articles remained hidden
  and returned the expected 404 for both endpoints. JTBC still exposes its two
  original findings, with matching source hash and no page-footer text.
- Private consistent snapshots, manifests, rollback journals and API-check results
  are retained outside the repository with restrictive permissions. No credentials
  or full article bodies are published as test evidence.

Deterministic validation: 40 focused extraction/import/repair tests passed; full
backend suite on the latest main ran 570 tests (556 passed, 14 PostgreSQL-only skips under SQLite).
All existing backend coverage gates passed. The three new implementation files
have 91% combined branch-aware coverage. PostgreSQL and client release checks run
in the required Verify workflow; these are distinct from the live checks above.


## The Fact Naver footer follow-up — 2026-12-13

The reported article `03d26f7d-f5ca-4b9a-b8f8-b86adb30d660` had a confirmed
terminal tip block. A private copy containing the article and its evidence
dependencies passed application, validation and exact rollback. The targeted
production transaction removed only the final 119 source characters and retained
a private rollback journal. Public detail and analysis returned matching
content hashes, READY analysis and its original grounded finding.
