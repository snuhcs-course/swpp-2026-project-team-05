# Same-fact links and wording tone

`pipeline/steps/expand_compare2.py` decides, with closed model checks (server/analysis/staged/wording.py), which two
comparisons kept for one highlight state the same fact and how every wording presents its fact.
`pipeline/steps/expand_db_patch.py` stores both through server/comparison_links.py. Tests run with a fake model and a
test database.

- The summary of a link quotes both wordings exactly, with 은/는 and 로/으로 chosen by the last syllable and the tone
  in brackets when known.
  `tests.test_comparison_links.WordingTests.test_particles_follow_the_last_syllable`.
- A pair the model leaves out is not linked; a wording it leaves out gets no tone.
  `tests.test_comparison_links.WordingTests.test_skipped_answers_link_nothing_and_label_nothing`.
- A same-fact link adds one comparison each way on the findings at the two wordings, never a second one to the same
  publisher, and delete_rows removes exactly those rows.
  `tests.test_comparison_links.LinkTests.test_a_same_fact_link_adds_one_row_each_way_once_and_deletes_exactly_them`.
- Words with no finding, or whose stored text moved, add nothing and are counted by reason.
  `tests.test_comparison_links.LinkTests.test_words_without_a_finding_or_moved_text_add_nothing`.
- Tones are stored on each article's own highlights next to the other frame_context keys, unknown ids are dropped,
  and restore puts back exactly what was there.
  `tests.test_comparison_links.LinkTests.test_tones_are_stored_on_each_articles_own_highlights_and_restore_exactly`.
