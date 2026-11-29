# Article body images test specification

| Field | Value |
| --- | --- |
| Status | Revised test design; multi-image acceptance coverage pending |
| Owner | Backend and Android maintainers |
| Source requirements | [Article images](../features/article-images.md), [UI](../ui/news-app-v1-ui.md), [Offline reading](../features/guest-offline-reading.md) |
| Last reviewed | 2026-11-29 |

## Scope and evidence boundary

Verify zero/one/multiple manually registered images, positions in an unchanged
body, image-only replacement/restore, detail-only API metadata, Reader geometry,
and preserving offline cache behavior. Thumbnail selection and list image UI,
Web image rendering and live image collection are outside this slice.

The local single-image implementation has baseline tests for protected data,
atomic registration, decoding, image loading and Room. They have not implemented
or verified this revised child-table/array/position contract. Keep their meaningful
preservation and failure oracles, adapt superseded single-image shape assertions,
and add the cases below. Do not label baseline successes as multiple-image
acceptance. `Tip` means the stated oracle still needs executable or device evidence.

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
v1 schema for migration; keep any requested device evidence separate.

## Postconditions

### Registration and integrity

1. A stored article owns zero, one or several ordered `ArticleImage` child rows.
   Image-less representatives never borrow another outlet's photo. Intentional
   article deletion cascades its metadata only, without deleting another
   article's metadata or a shared Storage file.
   The new child table uses the existing backend-only RLS/grants boundary;
   public image delivery does not permit direct client DB reads/writes.
   Tip: exercise related articles with independent lists and a shared URL;
   verify ownership, empty lists, child ordering, deletion boundaries and the
   existing PostgreSQL managed-table privilege checks for the new table.

2. Setting/replacing/clearing/reordering images changes only child metadata.
   Article identity, exact title/body/hash, timestamps, grouping, feed visibility,
   all analysis IDs/ranges/text/versions/context and all personal/activity data
   stay exactly equal. Analysis/comparison responses remain byte-for-byte equal.
   Tip: retain complete graph and response snapshots around several ordered
   list transitions, not just a single parent row assertion.

3. The submitted content hash must match the currently locked article. Offsets
   count Unicode code points, represent insertion boundaries in `[0, body length]`,
   and preserve exact whitespace/newlines. UTF-8 byte counts or UTF-16 indexes
   are not accepted as an alternative coordinate contract.
   Tip: test offset 0/end and interior boundaries around Korean/non-BMP text;
   reject negative, out-of-range, noninteger/boolean and stale-hash inputs.

4. Array order produces contiguous per-article `display_order`. Positioned
   offsets are nondecreasing; equal offsets preserve array order. A repeated
   file URL at different genuine locations is allowed. An identical list
   preserves existing child IDs and performs no writes.
   Tip: cover same-position photos, reorders and same-URL reuse; reject a
   decreasing positioned sequence while retaining unplaced entries in order.

5. An explicit null position is retained as unplaced metadata and not rendered.
   It is never defaulted to zero or moved to the article's end. Other valid
   positioned images remain usable. Missing positions reject operator input.
   Tip: cover mixed/all-unplaced lists and inspect both saved rows and rendered
   blocks; verify dry-run positioned/unplaced totals separately from article counts.

6. Each entry replaces the complete desired image list. Empty `images: []`
   clears it; absent/null/singular `image` input does not silently clear it.
   Optional omitted caption/alt text becomes null. Changed/cleared/unchanged
   article counts are disjoint, with an empty batch and empty -> empty as no-ops.
   Tip: exercise empty -> A -> A+B -> reordered list -> empty and all count cases,
   including a replacement whose old caption must not leak into another photo.

7. Unknown/conflicting/duplicate article selectors, unknown fields, malformed
   URLs, credentials, wrong origin/bucket, query/fragment/signed/traversal URLs,
   invalid dimensions and non-text caption/alt values reject the whole batch.
   Dry-run validates/counts without writes, uploads or backup creation.
   Tip: put an invalid later entry after a valid article, use invalid-field
   partitions, and assert no image row or protected parent data was changed.

8. Apply locks parent articles in deterministic order, revalidates body/hash,
   and backs up each locked previous ordered list before writing. Failed backup,
   disappearing targets or a later write failure rolls back all child changes.
   Concurrent writers back up their actual locked predecessor, not a stale read.
   Tip: inject backup/late-write failures and overlapping PostgreSQL writers;
   compare restore manifests, child lists and parent timestamps.

9. Restore uses the same image-only path, keeps intervening analysis work, and
   rejects a changed body/hash. No registration/restore calls analysis imports,
   dataset replacement, hydration, publisher/Storage downloads or an AI provider.
   Normal non-destructive analysis reimports preserve the image rows; new
   articles have none.
   Tip: restore a prior multi-image list after an analysis-only edit, reject
   a stale-body restore, and retain import-preservation tests plus failing spies.

### API and client decoding

10. Detail returns its own full ordered `images` array beside the frozen body
    and content hash. Existing list/search/Saved/publisher-preview/trend and
    representative-summary payloads and query counts remain unchanged. Detail
    adds at most one image query regardless of the number of children; read
    requests do not fetch remote files. Visibility and analysis contracts hold.
    Tip: compare 0/1/many-image detail query counts, exact non-detail payloads,
    visibility and deterministic analysis snapshots, with failing network spies.

11. An older server's absent/null images field yields text-only compatibility.
    A malformed entry loses only that photo; valid siblings remain. A non-array
    or conflicting positioned order falls back to text-only without inventing
    placements. Unplaced nulls are distinct from missing/invalid positions.
    Required article fields and source-hash errors retain their strict behavior.
    Tip: use mixed-validity decoder fixtures and a separate mismatched analysis
    hash; assert neither a bad photo nor fallback hides valid text/analysis.

### Reader rendering and interaction

12. Derived text blocks concatenate to the exact original body, with no extra
    placeholders/caption text/newlines. Images appear at top/interior/end and
    tied offsets in the required order. No-image/all-unplaced articles retain
    their prior text layout. UTF-16 slicing maps back to correct global ranges.
    Tip: use round-trip/property cases across boundary positions, repeated
    text and emoji; assert image/text block order and original text/hash equality.

13. Findings and sentences crossing an image boundary retain global ranges,
    original text and IDs. Their spans are clipped to the actual text fragments;
    taps on either marked fragment open the same finding. Captions do not
    become finding targets or shift stored analysis coordinates.
    Tip: render one cross-boundary finding and one adjacent finding around
    multiple photos, then assert taps, displayed ranges and unchanged IDs.

14. The common Reader geometry mapping drives scroll selection, comparison
    focus and coach marks across all text blocks. It uses real marker-fragment
    bounds rather than a rectangle spanning a photograph. Deduplicate fragments
    by finding ID and retain first/last and same-line sequential behavior.
    Tip: extend selection and component tests with images above/between markers,
    a split marker and tied-line findings; assert targeting through both directions.

15. A -> B -> Back restores the source article's logical reading location even
    after image failure or metadata reflow. Explicit comparison focus reaches
    its real target block and wins over ordinary restore. A changed content hash
    invalidates stale anchors. Programmatic restoration adds no false haptics.
    Tip: retain navigation tests and add changed-photo-layout restoration,
    top/middle/end target ranges and a source-hash mismatch case.

16. Loading reserves each photo's dimensions; success does not move text.
    Reader fits each whole photo without distortion/cropping, bounds exceptionally
    tall areas at 960 dp, and preserves separate captions. Analysis toggles
    change neither photo geometry nor the comparison-sheet flow. That sheet
    gains no photos or restored full-article section.
    Tip: test delayed success for several aspect ratios and toggle states;
    retain existing sheet-flow oracles and inspect long captions in both themes.

17. A failure removes only its own image/caption area, with no persistent blank
    tile or error copy, and keeps a visible text anchor during scrolling. Multiple
    failures above the viewport do not double-adjust/clamp away the anchor. A
    photo-only viewport falls back to the adjacent reading position. Remaining
    images, body, findings and save controls continue working.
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
    Tip: migrate exported v1 rows, round-trip a multi-image detail, refresh only
    summary metadata, then replace/clear images and compare protected cached rows.

20. One bounded image loader shares byte caches without API/Storage secrets and
    requests only visible/nearby photos. Missing/evicted/offline bytes, unplaced
    or malformed image metadata never remove complete Saved text/analysis or
    block article navigation. Actual image registration is never a deployment
    side effect; list thumbnails and permanent photo downloads remain deferred.
    Tip: use intercepted requests to verify viewport gating, request headers and
    24/80 MiB bounds; reopen complete offline Saved articles with no photo bytes.
    Record any real-image/device result separately from these local fixtures.

## Review and implementation handoff

- [x] Scope follows the multiple-image/position request and defers thumbnails.
- [x] Data ownership, exact text/hash preservation and unknown-position policy are explicit.
- [x] Existing single-image code/evidence is identified as insufficient for this revision.
- [ ] Implement and verify the revised oracles; replace each `Tip` only with exact evidence.
- [ ] Perform a real-image device pass only when requested and after selected images are registered.

There is no claim of completed multi-image implementation, live Storage setup,
production migration/backfill, AI quality measurement or current-device success.
