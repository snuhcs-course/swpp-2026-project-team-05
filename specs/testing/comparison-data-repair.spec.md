# Reciprocal comparison data repair

Reviewed intent: 2026-11-30. This is an additive repair of stored analysis, not a
schema, API, Reader, or analysis-pipeline change. An incoming comparison passage
does not by itself establish a new A–G finding.

## Preconditions and boundaries

Use a private, consistent backup of publishers, clusters, articles, propositions,
findings and comparisons. Each source and target must still be visible, active,
clustered, and exactly grounded in the stored title/body. Never fetch newer
article text or run a model during the repair. Preserve all existing rows.

## Postconditions

- New findings require an existing pair-specific A–G explanation. Resolve its
  category from the stored comparison wording and require that category in the
  original finding. A source finding's combined explanation is not a pair
  explanation and must never be copied wholesale. An omission/focus-only summary
  cannot create a finding. Tested by:
  `tests.test_comparison_repair.ComparisonRepairTests.test_pair_evidence_not_source_overview_establishes_new_finding`,
  `tests.test_comparison_repair.ComparisonRepairTests.test_unclassified_pair_cannot_create_analysis`.
- Each new comparison swaps the two stored, exact sentence/marker locations.
  Original publisher names and quote order in the pair explanation are retained;
  no relative pronoun, speaker, or reversed judgment is invented. The source
  expression's ownership must be witnessed by an existing, grounded comparison
  at that exact location. Tested by:
  `tests.test_comparison_repair.ComparisonRepairTests.test_reverse_locations_and_ownership_are_grounded`,
  `tests.test_comparison_repair.ComparisonRepairTests.test_title_and_non_bmp_locations_keep_codepoint_offsets`,
  `tests.test_comparison_repair.ComparisonRepairTests.test_unknown_or_conflicting_ownership_is_skipped`.
- An exact existing destination finding is reused without changing its text,
  categories, explanation, order or proposition. Focus-only comparisons may
  link back through a finding independently established at that same location;
  they do not supply its classification. Tested by:
  `tests.test_comparison_repair.ComparisonRepairTests.test_existing_finding_is_reused_without_reclassification`,
  `tests.test_comparison_repair.ComparisonRepairTests.test_classified_pair_enables_existing_focus_only_return_link`.
- Preserve marker uniqueness and the comparison sentence unique key. Do not
  insert a new finding over an existing marker. Preserve existing publisher
  pages; every eligible publisher may receive its own page. The former
  three-publisher cap was removed by #155 and is not a current repair limit.
  Tested by:
  `tests.test_comparison_repair.ComparisonRepairTests.test_conflicting_markers_and_sentence_keys_are_preserved`,
  `tests.test_comparison_repair.ComparisonRepairTests.test_existing_pages_are_preserved_and_every_publisher_gets_a_page`.
- Hidden, inactive, unclustered, stale, self-targeted or ungrounded relations are
  not repair evidence. New propositions belong to the destination's current
  cluster, even if earlier imports moved an article. Tested by:
  `tests.test_comparison_repair.ComparisonRepairTests.test_invalid_evidence_and_unavailable_articles_are_excluded`,
  `tests.test_comparison_repair.ComparisonRepairTests.test_cross_cluster_relation_uses_destination_cluster`.
- The proposal is deterministic and idempotent. It contains inserts only;
  article bodies/hashes, existing analysis, feed exposure and user data are
  unchanged. Tested by:
  `tests.test_comparison_repair.ComparisonRepairTests.test_repeat_run_is_empty_and_existing_rows_are_unchanged`.
- Applying a proposal requires its original backup to match the locked database
  and the proposal to match a fresh deterministic derivation. Apply all inserts
  in one transaction, with a private journal of their IDs for rollback. A stale
  backup or edited proposal must fail before inserting anything. Tested by:
  `tests.test_comparison_repair.ComparisonRepairTests.test_stale_snapshot_or_edited_plan_is_rejected`.
- Preparing a proposal is offline, creates a private file with mode 0600, and
  refuses to overwrite an existing plan. Tested by:
  `tests.test_comparison_repair.ComparisonRepairTests.test_prepare_is_offline_private_and_does_not_overwrite_an_existing_plan`.
- Confirm the originally reported 뉴시스 → 매일경제 path using the public Reader
  API after the repair. Record remaining exclusions separately from completed
  repairs; do not report missing relations as newly measured UI bug frequency.
  Tested by:
  `tests.test_comparison_repair.ComparisonRepairApiTests.test_existing_reader_api_projects_repaired_bidirectional_evidence`.
  Tip: verify the reported production articles separately from this offline fixture.

## Stored-data verification — 2026-11-30

The additive repair inserted 746 findings, their 746 propositions, and 917
reverse comparisons across 444 articles. Of those articles, 39 previously had
no standalone findings. These are recovered stored relationships, not a new
model evaluation or a claim of complete editorial annotation.

All 1,365 article rows, 1,949 original findings, 3,322 original comparisons,
894 original propositions, publisher rows and cluster rows matched the private
pre-repair snapshot after the commit. A second proposal contained no inserts.
The full snapshot was first rehearsed against model validation in a local
database; deleting precisely the inserted IDs restored all six original tables.
The private compressed backup and insertion journal remain outside the repository.

Public Reader API checks confirmed both directions of:

- 뉴시스 `c65eb194-4759-4421-9eb9-f2401eb889da` ↔ 매일경제
  `2a46c59d-6237-48cc-99e4-f7605358b080`. The latter now has three findings,
  including the stored consortium-permission passage and a return comparison
  to the original 뉴시스 article.
- The previously working 예산안 pair, 전자신문
  `32cb38c1-0b3d-437a-a544-b82c36e5611a` ↔ MBC
  `3ae360ec-1774-48e9-bd2d-d518fac951c2`.

Ambiguous classification, unknown/conflicting ownership, overlapping markers
remain explicit exclusions. Publisher-page capacity was a limit of the original
repair run, not the current uncapped projection. They were not filled
with invented analysis. No Reader, API, schema or ingestion behavior changed;
future imports are not automatically repaired by request handling.

Validation: all 15 focused repair tests passed, including the existing Reader
API integration, private proposal preparation and Unicode offsets. The live
checks above were performed separately from deterministic CI. The repository's
Verify workflow also checks the full backend suite and its coverage gates.
