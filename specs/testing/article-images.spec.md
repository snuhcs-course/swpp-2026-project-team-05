# Manually registered article images test specification

| Field | Value |
| --- | --- |
| Status | Draft; executable coverage not implemented |
| Owner | Backend and Android maintainers |
| Source requirements | [Article images](../features/article-images.md), [UI](../ui/news-app-v1-ui.md), [Offline reading](../features/guest-offline-reading.md) |
| Last reviewed | 2026-11-29 |

## Scope and preconditions

Manual image metadata registration, additive article responses, Android image
presentation, and preservation of existing analysis/offline behavior. Product
direction is user-approved; the detailed cases below remain a draft for the
implementation review. No passing tests, live bucket, or deployment are claimed.

Use isolated fixture articles with TITLE/BODY findings, multiple comparison
targets, economic/frame context, a cluster issue table, Saved relationships,
reactions, and views. Retain exact snapshots before mutation. Image fixtures are
local JPEG/PNG/WebP files or fake-loader responses, including portrait/landscape
and failure. Never use production credentials or live publisher/Storage calls.

## Postconditions

### Registration and data integrity

1. An image-only update resolves an existing article by ID or exact canonical
   URL, writes only its four image columns, and changes no article identity,
   text/hash, timestamps, analysis rows/IDs/offsets/versions/input hashes,
   economic/frame/issue data, Saved, subscription, reaction, or view record.
   Repeating identical input reports unchanged rather than rewriting rows.
   Tip: snapshot every protected field and relationship around the image-only
   service; assert exact equality, unchanged counts, and a repeated no-op.
2. A valid full image object replaces prior metadata; an omitted caption becomes
   null. Explicit `image: null` clears all four columns. An empty batch is a no-op.
   Tip: cover none → image A → image B → none and verify unrelated articles are
   untouched and changed/unchanged/cleared counts are accurate.
3. Unknown/duplicate targets, conflicting ID/URL selectors, missing `image`, bad
   dimensions (including zero, negative, booleans, missing one dimension), bad
   caption types, and unapproved/non-HTTPS/signed/credential/query/fragment URLs
   reject the whole batch. Dry-run returns the same validation/counts but writes
   nothing. A disappeared row or write failure rolls back the whole application.
   Tip: place one invalid row after a valid row and inject a later DB failure;
   assert no partial write or article creation/deletion.
4. Applying/restoring image metadata does not call analysis import, dataset
   replacement, hydration, image download, or an AI provider. A failed backup
   prevents application; the restore manifest returns image metadata exactly to
   its prior state without reverting another analysis update.
   Tip: use failing dependency spies and an intervening analysis edit, then
   compare restored image fields and preserved intervening data separately.
5. Normal legacy analysis reimport of an existing canonical URL preserves its
   image fields; newly imported articles have null fields. An image-only update
   does not change the analysis dataset or cluster input hash.
   Tip: register an image, run the existing non-destructive importer with an
   image-free fixture, and verify image retention and normal importer behavior.

### API and grouping

6. Summary/detail and embedded representative summaries return the registered
   image object or null. The image always belongs to the exact displayed article;
   a representative without one never borrows a sibling outlet's image. Existing
   visibility rules, article IDs, page order, cursors, and ranking are unchanged.
   Tip: use a cluster with image A, image B, and an image-less article; vary the
   selected representative and compare pagination before/after an image patch.
7. Analysis and comparison payloads remain byte-for-byte equivalent for the
   same viewer. Their source hashes still match; opening a comparison target
   obtains its own image through normal article detail.
   Tip: compare deterministic analysis responses before/after image replacement
   and exercise A → B → A with independently registered images.
8. Adding photos introduces no body/byte loads, per-image DB query, Storage probe,
   or publisher fetch on a read request. Publisher headline-preview shape remains
   unchanged. Older clients can ignore the added metadata.
   Tip: compare query counts for short/long result pages, inspect selected
   columns, and install failing network spies around backend article reads.
9. Missing/null image fields from an older API and malformed optional image
   objects degrade to no photo on a new client. Valid article text/analysis still
   opens; genuine existing source-hash errors are not suppressed.
   Tip: add decoder fixtures for absence, null, bad URL/dimensions/caption, and
   a separate mismatched-analysis hash.

### Android presentation and state

10. Supported article rows use a small thumbnail without changing the target or
    creating an extra action. Reader reserves the supplied aspect ratio before
    loading, preserves the complete main photograph, and shows supplied caption
    text separately. No-image rows/Reader reserve no image space.
    Tip: cover landscape/portrait/no image, long headlines/captions, both themes,
    and enlarged text with fake image loading and measured image bounds.
11. A delayed image success does not shift article text. Failure removes image
    UI without a broken tile, an error message, or losing the visible reading
    anchor. Text, save controls, findings and navigation continue to work.
    Tip: resolve a fake request after scrolling into the body for success and
    failure separately; assert the same first visible text position.
12. Analysis toggles, marker targeting, scroll-synced selection including top/end
    boundaries, tutorial spotlights and A → B → Back remain correct with images.
    The compact trend/highlight strips and comparison sheet gain no photographs
    or full-article area. Decorative thumbnails add no repeated spoken headline.
    Tip: extend the existing Reader/portal component fixtures with registered
    images; retain their original navigation, text-range and selection oracles.
13. Fresh metadata updates can change the image URL with an unchanged
    `content_hash`; cached matching analysis stays reusable. Image requests use
    no API bearer/Storage administration headers, share a bounded image cache,
    and do not download the whole corpus eagerly.
    Tip: combine repository/fake-loader tests for URL replacement, analysis
    request counts, image request headers, visible-row loading and cache reuse.
14. The Room migration adds nullable metadata without deleting/changing existing
    article bodies, Saved ownership, analysis payloads/hashes, or cache timestamps.
    Summary/detail upserts retain the new metadata. An evicted/missing image file
    does not remove an otherwise complete offline Saved entry or block reading.
    Tip: migrate an exported v1 fixture, compare all existing rows, then reopen
    Saved after clearing only the image-loader cache and disabling the network.

## Deliberate non-goals and review

No guarantee of permanent offline photos, instant propagation into a fresh local
read cache, auto-cleanup of unreferenced Storage objects, external-image discovery,
multiple inline pictures, or Web image UI. Do not replace these gaps with fake
success metrics. A destructive whole-dataset replacement is not an image import.

- [x] The scope follows the user's manual-registration and minimal-change request.
- [x] Pending coverage is marked `Tip`; no existing test is claimed to cover new behavior.
- [ ] Review the detailed registration and UI cases before implementing tests.
- [ ] Record actual automated and requested device results after implementation.
