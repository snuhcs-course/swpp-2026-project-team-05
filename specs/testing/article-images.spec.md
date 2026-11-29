# Article body images test specification

| Field | Value |
| --- | --- |
| Status | Implemented; automated evidence and explicit manual-review gaps |
| Owner | Backend and Android maintainers |
| Source requirements | [Article images](../features/article-images.md), [UI](../ui/news-app-v1-ui.md), [Offline reading](../features/guest-offline-reading.md) |
| Last reviewed | 2026-11-30 |

## Scope and evidence boundary

Verify zero/one/multiple manually registered images, positions in an unchanged
body, image-only replacement/restore, ordered detail metadata, Reader geometry,
and preserving offline cache behavior. Discovery image previews are covered separately in [article-list-images.spec.md](article-list-images.spec.md);
Web image rendering and live image collection are outside this slice.

Automated tests cover image-only graph preservation, ordered replacement and
restore, detail query boundaries, Unicode/source-range mapping, shared-image
loading, Reader anchor preservation and Room migration. Exact identifiers are
listed below. `Tip` marks cases that have not been separately demonstrated; a
passed fixture does not imply live publisher/Storage availability.

## Fixtures and method

Use isolated articles from different outlets in one cluster, both with and
without TITLE/BODY findings, comparisons and economic/frame/issue context. Include
Saved ownership for two accounts, subscriptions, reactions and views. Snapshot
all protected fields/relationships, IDs, timestamps and analysis responses before
image registration. Use current exact hashes and stored text; never re-extract a
publisher page in deterministic CI.

Cover 0, 1 and several images; top/middle/end; two at the same boundary; positioned
and explicitly unplaced entries; reused URLs; portrait/landscape/extreme aspect
ratios; caption already present in the body; and delayed success/failure. Include
Korean, non-BMP emoji, repeated paragraphs and unchanged newline/whitespace cases.
Use local fixtures/intercepted image results, not live Storage or model calls.
Use isolated PostgreSQL for real transaction/locking tests and the exported Room
v1/v2 schemas for preserving upgrades; keep any requested device evidence separate.

## Postconditions

### Registration and integrity

1. A stored article owns zero, one or several ordered `ArticleImage` child rows.
   Image-less representatives never borrow another outlet's photo. Intentional
   article deletion cascades its metadata only, without deleting another
   article's metadata or a shared Storage file.
   The new child table uses the existing backend-only RLS/grants boundary;
   public image delivery does not permit direct client DB reads/writes.
   Tested by: `tests.test_article_images.ArticleImageTests.test_unicode_positions_unknown_placement_and_shared_asset_deletion`, `tests.test_auth_security_postgres.AuthConcurrencyTests.test_managed_tables_are_backend_only_without_breaking_guest_api`.

2. Setting/replacing/clearing/reordering images changes only child metadata.
   Article identity, exact title/body/hash, timestamps, grouping, feed visibility,
   all analysis IDs/ranges/text/versions/context and all personal/activity data
   stay exactly equal. Analysis/comparison responses remain byte-for-byte equal.
   Tested by: `tests.test_article_images.ArticleImageTests.test_registration_preserves_complete_graph_and_analysis_response`.

3. The submitted content hash must match the currently locked article. Offsets
   count Unicode code points, represent insertion boundaries in `[0, body length]`,
   and preserve exact whitespace/newlines. UTF-8 byte counts or UTF-16 indexes
   are not accepted as an alternative coordinate contract.
   Tested by: `tests.test_article_images.ArticleImageTests.test_invalid_batch_is_atomic_and_dry_run_has_no_side_effect`, `tests.test_article_images.ArticleImageTests.test_unicode_positions_unknown_placement_and_shared_asset_deletion`, `com.swpp.team5.frameless.ui.screens.ReaderBodyGeometryTest.textRoundTripsAtEveryCodePointBoundaryWithoutNormalizingWhitespace`.

4. Array order produces contiguous per-article `display_order`. Positioned
   offsets are nondecreasing; equal offsets preserve array order. A repeated
   file URL at different genuine locations is allowed. An identical list
   preserves existing child IDs and performs no writes.
   Tested by: `tests.test_article_images.ArticleImageTests.test_ordered_replace_clear_aliases_and_disjoint_counts`, `tests.test_article_images.ArticleImageTests.test_registration_preserves_complete_graph_and_analysis_response`.

5. An explicit null position is retained as unplaced metadata and not rendered.
   It is never defaulted to zero or moved to the article's end. Other valid
   positioned images remain usable. Missing positions reject operator input.
   Tested by: `tests.test_article_images.ArticleImageTests.test_unicode_positions_unknown_placement_and_shared_asset_deletion`, `com.swpp.team5.frameless.ui.screens.ReaderBodyGeometryTest.topMiddleEndAndUnplacedImagesHaveOneDeterministicReadingOrder`.

6. Each entry replaces the complete desired image list. Empty `images: []`
   clears it; absent/null/singular `image` input does not silently clear it.
   Optional omitted caption/alt text becomes null. Changed/cleared/unchanged
   article counts are disjoint, with an empty batch and empty -> empty as no-ops.
   Tested by: `tests.test_article_images.ArticleImageTests.test_ordered_replace_clear_aliases_and_disjoint_counts`, `tests.test_article_images.ArticleImageTests.test_invalid_batch_is_atomic_and_dry_run_has_no_side_effect`.

7. Unknown/conflicting/duplicate article selectors, unknown fields, malformed
   URLs, credentials, wrong origin/bucket, query/fragment/signed/traversal URLs,
   invalid dimensions and non-text caption/alt values reject the whole batch.
   Dry-run validates/counts without writes, uploads or backup creation.
   Tested by: `tests.test_article_images.ArticleImageTests.test_invalid_batch_is_atomic_and_dry_run_has_no_side_effect`.

8. Apply locks parent articles in deterministic order, revalidates body/hash,
   and backs up each locked previous ordered list before writing. Failed backup,
   disappearing targets or a later write failure rolls back all child changes.
   Concurrent writers back up their actual locked predecessor, not a stale read.
   Tested by: `tests.test_article_images.ArticleImageTests.test_backup_failure_and_late_write_failure_roll_back`, `tests.test_article_images_postgres.ArticleImagePostgresTests.test_overlapping_writers_backup_the_locked_predecessor`.

9. Restore uses the same image-only path, keeps intervening analysis work, and
   rejects a changed body/hash. No registration/restore calls analysis imports,
   dataset replacement, hydration, publisher/Storage downloads or an AI provider.
   Normal non-destructive analysis reimports preserve the image rows; new
   articles have none.
   Tested by: `tests.test_article_images.ArticleImageTests.test_restore_preserves_intervening_analysis_and_rejects_changed_body`, `tests.test_article_images.ArticleImageTests.test_registration_never_calls_analysis_import_hydration_or_http`, `tests.test_article_images.ArticleImageTests.test_analysis_reimport_preserves_images_and_new_articles_start_empty`.

10. Detail returns its own full ordered `images` array beside the frozen body
    and content hash. List/search/Saved/publisher-preview/trend and representative summaries gain only
    the derived thumbnail URL described in the discovery image specification.
    Their other fields, ordering and bounded query counts remain unchanged. Detail
    adds at most one image query regardless of the number of children; read
    requests do not fetch remote files. Visibility and analysis contracts hold.
    Tested by: `tests.test_article_images.ArticleImageTests.test_detail_images_and_summary_thumbnails_preserve_text_and_query_bounds`, `tests.test_article_images.ArticleImageTests.test_registration_preserves_complete_graph_and_analysis_response`.

11. An older server's absent/null images field yields text-only compatibility.
    A malformed entry loses only that photo; valid siblings remain. A non-array
    or conflicting positioned order falls back to text-only without inventing
    placements. Unplaced nulls are distinct from missing/invalid positions.
    Required article fields and source-hash errors retain their strict behavior.
    Tested by: `com.swpp.team5.frameless.data.NewsApiClientTest.optionalImagesDecodeWithoutWeakeningRequiredArticleFields`, `com.swpp.team5.frameless.data.NewsRepositoryTest.mismatchedAnalysisAndConfirmedDeletionAreNotCachedAsSuccess`.

12. Derived text blocks concatenate to the exact original body, with no extra
    placeholders/caption text/newlines. Images appear at top/interior/end and
    tied offsets in the required order. No-image/all-unplaced articles retain
    their prior text layout. UTF-16 slicing maps back to correct global ranges.
    Tested by: `com.swpp.team5.frameless.ui.screens.ReaderBodyGeometryTest.textRoundTripsAtEveryCodePointBoundaryWithoutNormalizingWhitespace`, `com.swpp.team5.frameless.ui.screens.ReaderBodyGeometryTest.topMiddleEndAndUnplacedImagesHaveOneDeterministicReadingOrder`.

13. Findings and sentences crossing an image boundary retain global ranges,
    original text and IDs. Their spans are clipped to the actual text fragments;
    taps on either marked fragment open the same finding. Captions do not
    become finding targets or shift stored analysis coordinates.
    Tested by: `com.swpp.team5.frameless.ui.components.ArticleImageAnchorTest.allPositionedPhotosLoadOnEntryAndSplitMarkerTapsKeepTheSameFinding`, `com.swpp.team5.frameless.ui.screens.ReaderBodyLayoutTest.splitMarkersUseRealFragmentsAndSharedGeometryRestoresTextAfterImageReflow`.

    Photo-adjacent whitespace is omitted from the displayed fragment only.
    Source blocks still reconstruct the exact body, interior paragraph breaks
    remain, and a photo following visible text has a single 12 dp top gap.
    Leading photos and whitespace-only fragments add no top gap. Findings after
    omitted whitespace still open the finding at the original global range.
    Tested by: `com.swpp.team5.frameless.ui.screens.ReaderBodyGeometryTest.photoBoundaryWhitespaceIsPresentationOnly`, `com.swpp.team5.frameless.ui.components.ArticleImageAnchorTest.photoBoundarySpacingIsCompactAndFindingTargetsKeepTheirSourceOffsets`.

14. The common Reader geometry mapping drives scroll selection, comparison
    focus and coach marks across all text blocks. It uses real marker-fragment
    bounds rather than a rectangle spanning a photograph. Deduplicate fragments
    by finding ID and retain first/last and same-line sequential behavior.
    Tested by: `com.swpp.team5.frameless.ui.screens.ReaderBodyLayoutTest.splitMarkersUseRealFragmentsAndSharedGeometryRestoresTextAfterImageReflow`.
    Tip: extend selection and component tests with images above/between markers,
    a split marker and tied-line findings; assert targeting through both directions.

15. A -> B -> Back restores the source article's logical reading location even
    after image failure or metadata reflow. Explicit comparison focus reaches
    its real target block and wins over ordinary restore. A changed content hash
    invalidates stale anchors. Programmatic restoration adds no false haptics.
    Tested by: `com.swpp.team5.frameless.ui.viewmodel.NewsViewModelTest.comparisonReaderNavigationPreservesSourceBackStackAndFocus`, `com.swpp.team5.frameless.ui.components.ArticleImageAnchorTest.sameHashMetadataReflowPreservesTheLogicalReadingPosition`, `com.swpp.team5.frameless.ui.screens.ReaderBodyLayoutTest.splitMarkersUseRealFragmentsAndSharedGeometryRestoresTextAfterImageReflow`.
    Tip: retain navigation tests and add changed-photo-layout restoration,
    top/middle/end target ranges and a source-hash mismatch case.

16. Loading reserves each photo's dimensions; success does not move text.
    Reader fits each whole photo without distortion/cropping, bounds exceptionally
    tall areas at 960 dp, and preserves separate captions. Analysis toggles
    change neither photo geometry nor the comparison-sheet flow. That sheet
    gains no photos or restored full-article section.
    Tested by: `com.swpp.team5.frameless.ui.components.ArticleImagesTest.delayedSuccessKeepsReservedPortraitBoundsAndCaptionOutsideText`, `com.swpp.team5.frameless.ui.components.ArticleImagesTest.extremePortraitMetadataStaysBoundedInAScrollingReader`.
    Tip: test delayed success for several aspect ratios and toggle states;
    retain existing sheet-flow oracles and inspect long captions in both themes.

17. A failure removes only its own image/caption area, with no persistent blank
    tile or error copy, and keeps a visible text anchor during scrolling. Multiple
    failures above the viewport do not double-adjust/clamp away the anchor. A
    photo-only viewport falls back to the adjacent reading position. Remaining
    images, body, findings and save controls continue working.
    Tested by: `com.swpp.team5.frameless.ui.components.ArticleImageAnchorTest.failuresAboveTheViewportPreserveReadingAnchorAndDoNotHideSiblingPhotos`, `com.swpp.team5.frameless.ui.components.ArticleImagesTest.delayedFailureRemovesEntireAreaAndReportsItsReservedHeightOnce`.
    Tip: resolve two fake requests independently and together above/inside/below
    the viewport, including a drag/fling, and compare logical anchors and sibling UI.

18. Captions/credits stay outside stored text. An operator-omitted caption that
    already exists in the body is not reintroduced. Source alt text is announced
    without duplicating identical caption text; no invented image descriptions
    or extra interactive image targets appear. Enlarged text remains usable.
    Tip: cover credit-only, caption/alt equality, absent descriptions and captions
    already in the body; inspect semantics and a requested large-text/theme pass.

### Cache, loading and rollout

19. A preserving Room migration retains every existing body, analysis/hash,
    Saved ownership and cache timestamp while adding ordered `images_json`
    metadata. Detail stores body/hash/images atomically; summary upserts do not
    erase cached detail photos. Same-hash URL/order/caption/position changes
    update metadata without invalidating matching analysis. Fresh empty detail
    arrays clear it explicitly.
    Tested by: `com.swpp.team5.frameless.data.ArticleImageMigrationTest.versionOneMigratesWithoutChangingAnyExistingColumnOrRelationship`, `com.swpp.team5.frameless.data.NewsCacheTest.imageMetadataReplacementRetainsVerifiedAnalysisAndOfflineSaved`.

20. One bounded image loader shares byte caches without API/Storage secrets and
    loads all positioned photos of the opened article without delaying text. Missing/evicted/offline bytes, unplaced
    or malformed image metadata never remove complete Saved text/analysis or
    block article navigation. Actual image registration is never a deployment
    side effect; discovery thumbnails reuse the same cache; permanent photo downloads remain deferred.
    Tested by: `com.swpp.team5.frameless.ui.components.ArticleImageAnchorTest.allPositionedPhotosLoadOnEntryAndSplitMarkerTapsKeepTheSameFinding`, `com.swpp.team5.frameless.ui.components.ArticleImagesTest.imageCacheHasExplicitMemoryAndDiskBounds`, `com.swpp.team5.frameless.data.NewsCacheTest.imageMetadataReplacementRetainsVerifiedAnalysisAndOfflineSaved`.
    Tip: use intercepted requests to verify all positioned photos start loading without scrolling, request headers and
    24/80 MiB bounds; reopen complete offline Saved articles with no photo bytes.
    Record any real-image/device result separately from these local fixtures.

21. Whole-line, space-padded single-cell caption rows, including those without
    an empty header, omit structural delimiters and empty/separator rows only in
    Android presentation. The caption/credit remains readable, inline pipes,
    unspaced absolute-value expressions and multi-column tables remain literal,
    captions use secondary 13sp/20sp typography rather than body typography,
    and concatenating source ranges still recovers the exact body. Markers after
    the caption retain their original tap/coach/scroll offsets.
    Tested by: `com.swpp.team5.frameless.ui.screens.ReaderBodyGeometryTest.captionTableMarkupIsHiddenWithoutChangingSourceCoordinatesOrLiteralPipes`,
    `com.swpp.team5.frameless.ui.screens.ReaderBodyGeometryTest.singleRowCaptionsAndCreditsDoNotNeedAnEmptyTableHeader`,
    `com.swpp.team5.frameless.ui.screens.ReaderBodyGeometryTest.textRoundTripsAtEveryCodePointBoundaryWithoutNormalizingWhitespace`,
    `com.swpp.team5.frameless.ui.components.ReaderCoachTargetTest.bodyCoachAfterPhotoAndCaptionUsesTheVisibleMarkerCoordinates`.

## Review and implementation handoff

- [x] Scope follows the multiple-image/position request and the later discovery-preview extension.
- [x] Data ownership, exact text/hash preservation and unknown-position policy are explicit.
- [x] Single-image prototype fields were replaced by the reviewed multi-image contract; discovery and Saved previews follow `article-list-images.spec.md`.
- [x] Implement the automated cases and record their exact scope; retain explicit manual-review gaps.
- [ ] Complete the remaining real-image device matrix: Reader anchors during drag/fling, image failures, large text/accessibility and haptics.

Initial Reader-image verification on 2026-11-29 (PR #123): SQLite suite 506 discovered / 12 PostgreSQL-only
skips; isolated PostgreSQL image/auth suite 14 passed; Android host suite 225
passed, lint and APK build passed. The APK was installed on the connected
SM-S901N. Installation is not a claim that all image-specific physical-device,
large-text/accessibility, drag/fling or haptic scenarios were manually exercised.
Live bucket/sample registration is tracked separately from deterministic tests.

The later discovery/Saved preview change (PR #125, tested `c4453a5`, merged
`590b755`) passed 236 Android host tests, lint and APK build. Home and Politics
received physical-phone layout spot checks; these do not complete the remaining
Reader/device matrix. Dated evidence is recorded in
[`docs/testing-documentation.md`](../../docs/testing-documentation.md).

On 2026-11-30 a read-only scan of all 1,277 stored articles found 176 caption-table
rows in 83 articles covered by the shared presentation rule, including single-row
captions without empty headers. The remaining pipe-bearing article contained
an ordinary publisher/reporter byline, which stays literal. No caption HTML or
Markdown image tags were found, and the 16 registered images had no metadata
caption duplicated in their stored bodies. This source-format audit is separate
from physical-device execution and does not claim all article screens were visited.
