# Manually registered article images and body placement

| Field | Value |
| --- | --- |
| Status | Implemented; selected-article registration is a separate operator step |
| Date | 2026-11-29 |
| Owner | Backend and Android maintainers |
| Scope | Manual body-image registration, additive detail/summary metadata, Android Reader, discovery previews and offline cache |
| Tests | [Article images](../testing/article-images.spec.md) |

## 1. Scope and delivery boundary

An article may contain zero, one, or several genuine images at different points
in its body. Preserve their reading order and position relative to the stored
article text. Use the existing Supabase project's Storage for delivery files and
one small PostgreSQL child table for metadata and placement.

Article images use one `ArticleImage` child table and an ordered detail array.
They have no duplicate single-image columns on `Article` and no effect on the
analysis dataset format or source text. Summary thumbnails are derived from the
first registered image as specified in §10.

Current scope includes Android Reader body images and the Android discovery
previews in §10. Web also derives discovery thumbnails from the additive image
URL; this does not establish positioned inline Reader images on Web.
No automatic image discovery, live backfill, upload screen, gallery, zoom viewer,
image proxy, download queue, new AWS service, or general media/asset system is
part of the application. Source collection and registration are separate operator
work; the initial requested sample is the latest 20 visible articles, registering
only actual body images found in those exact sources. Do not fabricate a photo
or borrow another article's image to reach a numeric target.

## 2. Preserve the reviewed article and analysis

An image belongs to one existing `Article`, not its story cluster, finding, or
comparison. Another outlet's article uses its own image list. Do not borrow a
sibling article's photo or infer a body image from an `og:image`/thumbnail alone.

Image registration may change only that article's image child rows. Preserve:

- article IDs, canonical URLs, publisher/cluster membership, exact title/body,
  publication time, visibility, feed flags, and existing article timestamps;
- `content_hash`, still SHA-256 of the UTF-8 bytes of `title + "\0" + body_text`;
- findings, propositions, comparisons, IDs, offsets, context/issue data,
  analysis hashes/versions/status/timestamps, and all personal/activity records.

Do not insert image placeholders, HTML, URLs, captions, or credits into stored
`body_text`, or clean captions out of existing reviewed text. Normal analysis
imports keep their current JSON format and hash inputs and leave image rows
untouched when updating the same article. New articles start with no image rows.
An intentional destructive article/dataset deletion is outside the image-update
workflow; its child metadata follows the article's deletion.

## 3. Minimal data model

Add `ArticleImage` with these fields; do not keep a second image source of truth
in `Article.image_*` or create a separate shared-asset model.

| Field | Contract |
| --- | --- |
| `id` | Internal primary key; not an externally referenced media identity |
| `article_id` | Foreign key to `Article`, cascade on intentional article deletion |
| `display_order` | Zero-based ordinal, unique within the article; derived from manifest array order |
| `body_offset` | Nullable, zero-based Unicode code-point insertion offset in the exact stored body |
| `url` | Stable public-object HTTPS URL in the configured project's `article-images` bucket; max 2048 characters |
| `width`, `height` | Positive 32-bit integer pixels of the uploaded, orientation-corrected file |
| `caption` | Optional supplied plain-text caption/credit, kept outside article text |
| `alt_text` | Optional actual source description, kept separate from a credit-only caption; never generated |

Use the per-article ordering constraint for retrieval. No URL/category/time index,
image counters, duplicate article timestamps, image-analysis hash, or media
revision table is needed. Application validation enforces position/hash rules;
simple positivity and ordering uniqueness belong in DB constraints too.

Apply the same backend-only PostgreSQL RLS/grants boundary as the existing
Django-managed tables when creating the child table. Migration `0017` applied
that policy only to the tables existing at that time; it does not automatically
protect a later table. Public Storage delivery does not grant clients direct
image-metadata table access or write privileges.

The same file URL may occur at different positions, and different articles may
reference the same public file. There is no uniqueness constraint on the URL.
Internal image-row IDs need not survive a changed full-list replacement, but an
identical registration must be a no-op, including its existing row IDs.

## 4. Position and order contract

`body_offset = k` inserts an image immediately before body character `k`. Valid
positioned offsets are `0 <= k <= len(body_text)` in Unicode code points:

- `0`: after the Reader heading/metadata and before its first body character;
- an interior offset: between the corresponding body text fragments;
- `len(body_text)`: after the final body character, before reactions/other UI.

For example, in `첫 문단.\n\n둘째 문단.`, offset `7` is just before `둘`.
Use verified paragraph boundaries for ordinary block photographs; the storage
contract also represents an exact interior insertion boundary when necessary.
Do not trim/normalize the body or derive positions from a paragraph number,
rendered pixel coordinate, UTF-8 byte index, or Kotlin string length.

The ordered image array is the single source of reading order. The server derives
contiguous `display_order` values from its indexes. Positioned offsets must be
nondecreasing in that order. Several images can have the same offset; show them
in array order without inserting synthetic characters into the body.

`body_offset: null` explicitly means that this real body image's exact placement
has not yet been verified. Retain its metadata and order, report it as unplaced,
and omit it from Reader rendering. Do not guess a location or move all unplaced
images to the beginning/end. No-image and all-unplaced articles retain the normal
text layout without a photo notice. A missing offset in operator input is an
error; it must never silently become zero.

Every registration entry supplies the article's current `content_hash`. Resolve
and revalidate it against the locked article at application time. A mismatch
rejects the batch; never shift offsets to make a mismatched body appear to fit.
There is no extra per-image text hash because article text remains immutable in
this workflow. A future text-replacement feature must explicitly revalidate both
analysis and image placements; it must not carry offsets across changed text.

## 5. Manual registration and restoration

Later, the operator selects actual body-photo/figure occurrences from each selected
article's original page, checks their adjacent text against the stored body, and
records their placement. Exclude page logos/chrome, ads, related-story thumbnails
and author-profile avatars. Responsive variants (`srcset`, `<picture>`, lazy-loader
URLs) for one occurrence are one image, not several. Reusing the same photo at
two genuine body locations is different from collecting its resolution variants.

Prepare one compressed JPEG, PNG, or static WebP per occurrence/file and record
its final dimensions. This first slice has one delivery variant, with no separate
thumbnail pipeline or paid transformations. Upload using the existing Supabase
project's dashboard: public reads, operator-only upload/delete. Clients and the
registration command need no Storage management credentials.

Use a new object URL when changing image bytes, for example
`articles/<article-id>/image-01-v2.webp`. Metadata-only caption/position/order
corrections may retain the same file URL. Do not overwrite a cached object's
bytes and expect article `content_hash` to invalidate its image cache.

Keep `set_article_images` as a separate image-only command with a JSON manifest,
`--dry-run`, and an exclusive new `--backup` path required for writes. Each
article entry supplies its complete desired ordered list. Example identifiers
and hash below are illustrative, not existing production values:

```json
{
  "articles": [
    {
      "article_id": "00000000-0000-4000-8000-000000000001",
      "content_hash": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
      "images": [
        {
          "url": "https://example.supabase.co/storage/v1/object/public/article-images/articles/article-id/image-01-v1.webp",
          "width": 1280,
          "height": 853,
          "body_offset": 7,
          "caption": "사진 제공: 해당 언론사",
          "alt_text": null
        },
        {
          "url": "https://example.supabase.co/storage/v1/object/public/article-images/articles/article-id/image-02-v1.webp",
          "width": 900,
          "height": 1200,
          "body_offset": null,
          "caption": null,
          "alt_text": null
        }
      ]
    }
  ]
}
```

An exact stored `canonical_url` may replace `article_id`; if both are supplied,
they must identify the same row. No fetch or canonical-URL rewrite occurs.
`images: []` clears the article's image rows. A missing/null `images`, singular
`image`, unknown fields, duplicate article targets/aliases, or an invalid image
rejects the batch. Optional omitted caption/alt text become null for that image;
a replacement never inherits another image's caption, description, or placement.

Validate IDs, exact hashes, bounds/order, dimension types (booleans are invalid),
plain-text metadata, and approved stable public URLs. Reject credentials,
non-HTTPS, other hosts/buckets, signed/expiring/query/fragment URLs and traversal
paths. Validation does not download a file or claim that supplied dimensions or
source attribution have been verified; the operator checks the prepared asset.

Validate the entire batch before writing. In one transaction, lock Article rows
in a deterministic order, recheck their current body/hash, and save a restore
manifest containing the locked rows' IDs, content hashes and previous ordered
image arrays before changing child rows. All image writers use the same parent
lock. Backup failure, missing articles, invalid data, or a later write failure
leaves all DB data unchanged. Use complete-list replacement/diffing inside the
transaction; never delete/recreate the parent article or run an analysis import.

An identical list performs no writes. Report disjoint article counts: `changed`
for a differing nonempty list, `cleared` for nonempty -> empty, and `unchanged`
for identical/empty -> empty. Also report positioned/unplaced image totals so
"registered" is not mistaken for "visible". Empty article batches are no-ops.
Dry-run performs no writes, uploads, or backup creation.

Restoration uses the same command and a different backup filename. It restores
only ordered image metadata and still requires a matching current content hash;
it must preserve intervening analysis changes. A backup from a rolled-back
attempt may remain and is not evidence of application. Replacing/clearing images
or deleting an article does not automatically delete Storage objects; shared
URLs may still be referenced. Clean unused objects separately and deliberately.

## 6. Shared API without list overhead

Add ordered `images: []` to ordinary article **detail**, alongside its existing
body and `content_hash`. Each entry contains `url`, `width`, `height`,
`body_offset`, `caption`, and `alt_text` with the contracts above. Lists never
receive full image arrays; §10 adds only a derived `thumbnail_url` to article
summaries and publisher previews. Following a comparison's article ID obtains that article's own full image
metadata through normal detail. Analysis/comparison payloads remain unchanged.

Reuse existing article visibility/auth rules; no public image-write endpoint or
separate metadata endpoint is needed. Fetch the ordered children in one bounded
additional detail query, independent of the number of images. Reads never probe
Storage/publishers, download bytes, or rebuild article content. Keep existing
other list fields, bounded query counts, representative choice, cursors and ranking.

Old clients ignore `images`. New clients treat an absent/null field from an older
server as no photos. A malformed optional image entry is skipped without losing
valid images, body or analysis. A structurally invalid collection (non-array or
conflicting positioned reading order) falls back to text-only; do not invent an
order. An explicit unplaced offset is not a malformed item. Required article
fields and analysis source-hash checks keep their existing strict behavior.

## 7. Android Reader and coordinate mapping

Derive ordered render blocks from the unchanged body and positioned images.
Text blocks retain their original global `[start, end)` ranges. Concatenating
only text blocks must reproduce the stored body exactly, including whitespace
and newlines. Never insert image-metadata captions or placeholders into this
string; existing source caption text remains intact. Convert
backend code-point offsets to Compose UTF-16 indexes using the existing verified
conversion before slicing, including non-BMP characters.

At a photo boundary, omit leading/trailing whitespace from the displayed text
fragment only; retain the complete source block and global offsets. Internal
paragraph breaks and articles without positioned photos keep their existing
layout apart from caption-table formatting below. Use a single 12 dp gap before a photo following visible text, instead of
rendering source blank lines in addition to image spacing. A leading photo gets
no extra top gap. Text geometry and annotated spans use the displayed fragment's
original global range, so compact spacing cannot shift finding targets.

Some stored sources wrap a photo caption in whole-line, space-padded
single-cell Markdown-style formatting (`| caption |`), with or without an empty
`|  |` header. Android Reader omits its structural outer pipes and empty/separator
rows. Keep the caption/credit itself, ordinary inline pipes, unspaced absolute-value
expressions such as `|x|` and multi-column tables. This is display segmentation:
the stored body, content hash, finding/comparison ranges, image positions and
cached source text remain unchanged. Visible fragments retain their original
global offsets; do not delete characters from reviewed database/fetched text.
Recognized captions use 13sp sans-serif text, 20sp line height and the muted
theme color, with 10dp separation before the following body. Normal body text
retains its 16sp/29sp serif style. Caption geometry still uses the same source
coordinate mapping as ordinary findings. Source-confirmed plain captions and
leading summaries use the optional ranges in
[article-body-formatting](article-body-formatting.md); this also preserves body
coordinates and the existing image order.

Use one shared Reader text-geometry mapping from global text ranges to each
rendered block's layout and real content coordinates, including scroll-content
padding, rather than assuming a single text layout. Marker taps, scroll-synced annotation,
comparison focus and coach marks must use this same mapping. Avoid independent
offset adjustments in each interaction handler.

A finding/sentence may cross a block boundary. Keep its original global ranges,
text and finding ID; clip its displayed spans to each text block. Tapping either
marked fragment opens the same finding. Resolve a target range to its actual
rendered text fragment. Scroll selection uses real marker-fragment rectangles,
deduplicated by finding ID, not one bounding rectangle that covers the intervening
photo. Retain existing top/end behavior, same-line ordering and haptic rules.

Keep article headings, analysis controls, comparison entry and existing
comparison-sheet flow. Do not add photos/full article bodies to the comparison
sheet. Photos are independent of the analysis toggle. Toggling changes no image
height or source positions. No extra image click action/gallery is added.

Reserve each positioned image's bounds from its supplied dimensions before
loading. Fit the full photo without cropping or distortion; cap exceptionally
tall image areas at 960 dp and fit within that area. Show supplied captions as
separate, quiet text. A successful load changes no reserved geometry. Known
absent/unplaced images allocate no space.

A failed image removes only its own reserved area and caption, without a broken
tile, message or permanent empty gap. Preserve the visible body-text anchor when
images above it collapse, including multiple failures and an in-progress scroll.
When the viewport contains only a photo, fall back to the adjacent reading
position rather than jumping to article start. Image success/failure never
changes analysis data or makes other photos disappear.

For A -> B -> Back, retain a logical text position plus its relative viewport
position when available, tied to article ID/content hash. Reuse the existing
navigation state; a raw pixel scroll offset alone is insufficient after an image
has failed or its metadata changed. Comparison focus overrides ordinary restore
when explicitly requested. Discard stale anchors across different article text.
Programmatic geometry restoration must not masquerade as a user selection or
produce extra haptics.

Keep supplied caption/credit outside the stored body. If that exact caption is
already present beside the photo in the reviewed body, the operator omits the
separate caption rather than deleting body text or applying fuzzy suppression.
Omit redundant alt text too when it merely repeats that same adjacent body
caption; retain a distinct source description when supplied.
Use supplied alt text for accessibility; avoid repeating an identical spoken
caption. With neither description nor caption, use a neutral image announcement,
not an invented description. Verify both themes and enlarged text.

## 8. Cache, loading and offline behavior

Use one shared Coil loader, with bounded 24 MiB memory / 80 MiB disk caches and
display-size decoding. Serve the precompressed file; smaller decoding does not
reduce downloaded bytes. On entering one article, obtain its entire image list
in the normal detail response and start loading all positioned photos
asynchronously. Do not add per-image API requests or scroll-triggered loading
state. Text remains readable while photos load, and unplaced metadata triggers
no file request. Reuse loaded bytes through the shared cache. No whole-corpus
prefetch, API bearer headers or Storage/DB credentials are attached to requests.

For Room, add one nullable `images_json` TEXT column to `cached_article` through
a preserving version 1 -> 2 migration. It stores only the ordered optional image
metadata from the same detail response as body/hash, not image bytes. A separate
client media table is unnecessary for this per-article read cache. Summary/list
upserts must not erase a previously cached detail image array. Fresh detail
replaces the complete metadata snapshot, including an empty array.

Keep bodies, Saved ownership, analysis payloads/hashes and existing cache
timestamps through migration. No destructive fallback. Room version 2 uses `MIGRATION_1_2` and an exported schema. Retain the version 1
schema, and use preserving follow-on migrations for future distributed versions
rather than rewriting installed migration history.

An image-only URL/caption/order/position update can have the same content hash.
It must update the detail cache without discarding matching analysis. Use new
file URLs for changed bytes; keep existing article-read TTL/refresh rules, with
no new polling, image revision table or dataset-wide cache clear.

Photo bytes are best-effort image-cache entries. Missing/evicted/offline photos,
unplaced metadata or a skipped malformed photo never make an otherwise complete
Saved article incomplete. Body, analysis, article navigation and saving retain
their existing semantics. Permanent offline photo downloads remain deferred.

## 9. Implementation and rollout

The implementation uses Django migration `0018_article_images`, the
`set_article_images` management command, detail-only `images`, a preserving Room
migration, a shared image loader and the Reader's global text-geometry mapping.
The linked test specification names exact automated checks and explicit remaining
manual review gaps. Passing local fixtures do not imply publisher availability
or permanent offline image downloads.

Set `ARTICLE_IMAGE_BASE_URL` to the public bucket root, for example
`https://<project>.supabase.co/storage/v1/object/public/article-images`. The image
command needs the existing server DB connection and that public URL; Storage
management credentials remain outside the application. Keep manifests, original
pages, files and restore points outside git. For a reviewed manifest:

```sh
python manage.py set_article_images /absolute/path/images.json --dry-run
python manage.py set_article_images /absolute/path/images.json --backup /absolute/path/restore-before-images.json
# A restore uses another new backup filename and rechecks the current text hash.
python manage.py set_article_images /absolute/path/restore-before-images.json --backup /absolute/path/restore-before-rollback.json
```

Roll out the additive DB migration before the new backend, then distribute the
Android build. Apply only reviewed migrations, never image registration as a
side effect of deployment. Selected/recent-article source collection, upload and registration remain
separate operator steps with their own backup and protected-data check. Web list thumbnails use the same summary metadata, and
thumbnail rendering follows §10.

## 10. Discovery thumbnails and publisher previews

Article summaries and publisher recent-article previews expose nullable
`thumbnail_url`: the first child image in `display_order`, including a genuine
image whose body position is still unplaced. Use only that article's own image;
never choose another article/cluster image or change the topic representative
to obtain a photo. An absent image or invalid optional URL becomes null. No
image transformations, copied cover columns, schema migration or paid service
is needed. Reuse the stable public file and existing bounded image cache.

Project the first URL with an indexed scalar subquery in the existing list
query, including representative articles, Saved and publisher previews. Do not
hydrate body text or full image arrays, fetch article detail per row, or issue
one query per thumbnail. Publisher previews return at most five latest eligible
articles per publisher through the existing bounded window query.

Android Home `주요 뉴스` and News `전체 뉴스`/`정치`/`사회`/`경제` use editorial
groups of at most eight stories. Within each group, show photo stories first in two equal columns,
followed by full-width headlines for stories without a valid photo. Preserve server order within each partition and every Reader
destination; do not omit stories to fill a visual quota. Headlines naturally
occupy one or two lines, followed immediately by quiet publisher/source-count
metadata. Do not reserve a blank second title line or add photo/text section
labels. Photo cards use 16:9 crops, modest corners, and titles capped at two
lines. Photo cards always form complete pairs. An odd last photo candidate stays in
the text-headline partition, in its original relative order, so no article is
lost and no single wide card or vacant grid cell is introduced. Empty partitions
allocate no heading or placeholder.

Group each fetched API page separately. Retain cumulative page boundaries with
the existing News section snapshot, so appending a page never repartitions the
last partial group of an earlier page. Reader return and section round trips
derive identical item keys/order from that snapshot. Explicit refresh may
replace the groups. Pagination observes visible rendered block keys near the
end, rather than comparing lazy item indexes with the raw article count.
This remains client presentation state, with no new API or database structure.
An image failure retains its card position, title and action while removing the
failed image area; it does not move stories between groups during reading.

Saved and an opened publisher's article list retain an 80×60 dp right-hand thumbnail,
with 4:3 cropping, 6 dp corners and a 12 dp text gap. Missing/failed photos use
the full text width without a replacement icon or empty tile. Reader continues
fitting whole images at their original ratio. Saved retains the server's saved
order and pagination, with no photo/text grouping. Offline thumbnails are best
effort from the same bounded image cache and never determine offline eligibility.

Home `구독한 언론사` and each publisher block in News `언론사` instead share
one compact preview layout. From at most five recent articles, reserve the first
two with photos for cards and show up to three remaining articles as text-only
headlines above them. Preserve input order within both groups; never repeat an
article in both groups. Two photo cards sit side by side with equal width and
16:9 images, then two-line titles. With only one photo candidate, keep that article as a text headline alongside
up to three other headlines in original order; no single photo card is shown.
With none, retain up to three plain headlines. A photo failure removes its image area while retaining
the headline and Reader destination. Publisher identity/subscription actions and
Home's selected-logo behavior remain unchanged.

Search and trends may decode/ignore the additive URL; Web discovery consumes it. Their
current UI does not gain thumbnails in this scope. Older responses without the
field remain text-only. In-memory list caches carry the optional URL; complete
offline Saved summaries may derive it from their existing cached detail images.
Do not put partial thumbnail metadata in the full-detail `images_json` snapshot
or change the offline completeness rule.

Behavioral checks: [Discovery image tests](../testing/article-list-images.spec.md).
