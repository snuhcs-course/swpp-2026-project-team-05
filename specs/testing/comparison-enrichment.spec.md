# Comparison enrichment (S7 sibling comparisons, S8 wording tone)

Stages run on stored analysis after import: `manage.py enrich_comparisons`
(server/comparison_enrichment.py, server/analysis/staged/enrich.py). The model
only picks from closed options; code builds the candidates, the summary and the
rows. Planning never writes; every write has an exact undo.

## S7 sibling comparisons

- Two outlets compared to the same highlight of a hub article, from different
  publishers, visible and grounded, and not yet linked both ways, form one pair
  with a stable id. Tested by:
  `tests.test_comparison_enrichment.EnrichmentTests.test_outlets_compared_only_through_a_hub_become_one_stable_pair`.
- A shown pair adds one comparison per direction on the existing finding at
  each side, with the target location, owner and speaker of the hub's row and
  a code-written summary that starts with the A–G label and quotes both
  phrases exactly. Rollback deletes exactly the journalled rows. Tested by:
  `tests.test_comparison_enrichment.EnrichmentTests.test_shown_pair_adds_one_row_each_way_and_rollback_removes_exactly_them`.
- Withheld pairs, pairs the model skipped, summaries that do not quote both
  phrases, and sides without a finding add nothing. Tested by:
  `tests.test_comparison_enrichment.EnrichmentTests.test_withheld_skipped_or_unanchored_pairs_add_nothing`,
  `tests.test_comparison_enrichment.EnrichmentTests.test_particles_follow_the_last_syllable`.

## S8 wording tone

- Each highlight with a comparison page gets POS, FACT or NEG, stored on its
  own article as `frame_context["wording_tone"]`. Other frame_context keys are
  unchanged, tones of deleted highlights are dropped, labelled highlights are
  not asked again, and restore puts the previous value back. The backup file
  is never overwritten. Tested by:
  `tests.test_comparison_enrichment.EnrichmentTests.test_tones_are_stored_on_each_articles_own_highlights_and_restore_exactly`.
- Reviewed labels can replace the model; without a key and without labels the
  command stops. Tested by:
  `tests.test_comparison_enrichment.EnrichmentTests.test_reviewed_labels_replace_the_model`.
- Both sides of a comparison read the same stored tone. Tested by:
  `tests.test_news_api.NewsApiTests.test_wording_tone_reads_the_same_from_both_sides_of_a_comparison`.
