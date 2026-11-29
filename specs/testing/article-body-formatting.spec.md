# Article body formatting tests

Source: [article-body-formatting](../features/article-body-formatting.md).

- Valid SUMMARY/CAPTION code-point ranges are returned only for their exact
  content hash. Unknown kinds, bool/noninteger offsets, overlap, reversed/out-of-
  bounds ranges and stale content produce a safe plain-text fallback at read.
  Tested by: `tests.test_article_body_formatting.ArticleBodyFormattingTests.test_validation_and_safe_read_fallback`.
- Applying a manifest validates the whole transaction before writing; a stale
  row leaves every row untouched. Dry runs do not write. Apply creates an
  exclusive private backup that can restore the previous optional metadata.
  No title/body/hash or analysis row changes.
  Tested by: `tests.test_article_body_formatting.ArticleBodyFormattingTests.test_atomic_apply_backup_and_restore`.
- Regular import validates explicit formatting and retains existing metadata
  when it is omitted for unchanged source text.
  Tested by: `tests.test_news_import.NewsDatasetImportTests.test_optional_formatting_is_validated_and_preserved_when_omitted`.
- Android decoding and cached detail preserve ranges, including astral characters;
  unsupported/malformed optional values fall back without hiding text.
  Tested by: `ArticleBodyFormattingTest.decoderAndCachePreserveCodePointRanges`.
- Body block splitting preserves image order and original source coordinates;
  summaries/captions retain markers across blocks and add no synthetic text.
  Tested by: `ArticleBodyFormattingTest.formattedBlocksKeepSourceCoordinatesAcrossImages`.
- Room upgrades retain saved article/analysis data while adding optional formatting.
  Tested by: `ArticleImageMigrationTest.formattingUpgradePreservesExistingDetailAndSavedRelations`.
- Web summary/caption styling preserves expression click targets and plain body text.
  Tested by: `ArticlePage.test.tsx > formats confirmed summaries and captions without losing finding actions`.
- Android summary/caption typography is 14sp/13sp, marker taps remain exact and
  semantics-driven scrolling preserves a deliberate manual choice.
  Tested by: `ReaderBodyFormattingInstrumentedTest.secondaryTypographyPreservesMarkerSelectionAndIdleManualChoice`.
- On the installed phone, compare a summary with overlapping green/purple markers,
  a source-confirmed plain caption and a legacy pipe caption in both appearance
  modes. No oversized caption or analysis-offset drift is acceptable.
  Tip: record representative installed-device checks separately from host coverage.
