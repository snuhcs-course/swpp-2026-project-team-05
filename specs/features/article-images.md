# Manually registered article images

| Field | Value |
| --- | --- |
| Status | Draft specification; not implemented |
| Date | 2026-11-29 |
| Owner | Backend and Android maintainers |
| Scope | Manual image registration, shared API metadata, Android presentation and cache |
| Tests | [Article images](../testing/article-images.spec.md) |

## 1. Scope and invariants

An operator may attach one genuine representative image to an existing article.
Use the existing Supabase project's Storage for the file and PostgreSQL for its
metadata. Android shows the image where appropriate; articles without an image
keep the existing text presentation. No automatic image discovery, crawler,
upload screen, gallery, image proxy, queue, new AWS service, or media table is
introduced. Web continues to work as a text client of the additive API; Web image
presentation is outside this first slice.

An image belongs to `Article`, not `StoryCluster`, `ExpressionFinding`, or
`FindingComparison`. A topic row uses its selected representative article's
image. It must not borrow another outlet's photograph when that representative
has none. Opening another article uses that article's own image.

Image registration changes only the four metadata fields below. Preserve article
IDs, canonical URLs, publisher/cluster membership, exact title/body, publication
time, visibility, feed flags, existing timestamps, and all analysis and personal
records. In particular:

- `content_hash` remains SHA-256 of `title + "\0" + body_text` only.
- Do not change findings, propositions, comparisons, offsets, economic/frame
  context, the issue table, analysis input hashes/versions/status/timestamps,
  Saved relationships, subscriptions, views, or reactions.
- Captions remain separate metadata. Do not insert them into, remove them from,
  or otherwise clean the already-reviewed title/body, even if text repeats.

## 2. Minimal metadata

Add nullable columns to the existing `Article` table; existing rows start with
no image. Do not store image bytes or create image lookup indexes.
Preserve existing PostgreSQL grants/RLS; operator registration is not a new
client-facing API or permission.

| Column | Contract |
| --- | --- |
| `image_url` | Stable HTTPS public-object URL; maximum 2048 characters |
| `image_width` | Positive integer pixel width of the uploaded, orientation-corrected file |
| `image_height` | Positive integer pixel height of that file |
| `image_caption` | Optional plain-text caption/credit supplied with the actual image; never generated |

A registered image requires URL and both dimensions together. No image means
all four columns are null. A replacement supplies a complete image object;
an omitted caption becomes null rather than retaining the previous image's
credit. Do not infer a photograph's caption from the headline.

## 3. Manual registration

1. Select an actual image associated with the exact article and retain any
   supplied caption/credit. Prepare one reasonably sized JPEG, PNG, or WebP for
   delivery, resizing/compressing before upload rather than serving camera-size
   originals. Record its final dimensions. This slice has one delivery file,
   not separate thumbnail/original variants or paid on-demand transformations.
2. Upload through the Supabase dashboard to an `article-images` bucket. Published
   objects are publicly readable; upload/delete access remains operator-only.
   Put no Storage management credentials in either client.
3. Use a new object path when replacing a photo, for example
   `articles/<article-id>/photo-v2.webp`. Do not overwrite a cached URL. An
   optional image digest in the filename is unrelated to article `content_hash`.
4. Register the URL against an existing article through a small image-only
   management command, planned as `set_article_images`. It accepts a separate
   JSON manifest and `--dry-run`. This command is not implemented by this spec.

Example manifest (IDs and host are illustrative):

```json
{
  "articles": [
    {
      "article_id": "00000000-0000-4000-8000-000000000001",
      "image": {
        "url": "https://example.supabase.co/storage/v1/object/public/article-images/articles/00000000-0000-4000-8000-000000000001/photo-v1.webp",
        "width": 1280,
        "height": 853,
        "caption": null
      }
    }
  ]
}
```

`canonical_url` may identify an existing article instead of `article_id`; match
the exact stored value without fetching or rewriting it. If both are supplied,
they must resolve to the same row. Reject unknown articles, duplicate targets,
missing `image` keys, malformed metadata, non-positive/non-integer dimensions,
or URLs outside the configured project/bucket's public-object HTTPS origin/path.
Reject credential-bearing, signed/expiring, query-bearing, and fragment URLs.
`"image": null` explicitly clears all four fields. An empty manifest is a no-op.

Validate the whole batch before changing anything. On application, resolve/lock
the target rows in one transaction and update only the four whitelisted columns.
An article disappearing before application or any write failure rolls back the
batch. Dry-run performs no writes or uploads and reports validation errors and
proposed counts against the current rows. Report disjoint changed/unchanged/
cleared counts: non-null replacement, identical state, and removal of an existing
image respectively. Clearing an already image-less article is unchanged.

Before writing, save the locked target rows' IDs and previous image metadata as
a restore manifest within the same registration transaction, so another image
writer cannot invalidate the backup. A failed backup prevents writes. Restoration
uses the same image-only path, including explicit nulls, without restoring or
overwriting unrelated concurrent analysis work. Uploads occur before DB
registration; DB failure may leave an unused object, never a half-updated batch.
There is no automatic object deletion on image clearing, replacement, or article
deletion in this slice; clean unused assets deliberately after checking references.

### Keep analysis imports separate

Do not use `import_dataset`, `replace_news_dataset`, article hydration, or an
analysis refresh to attach images. Keep the analysis dataset format and its hash
inputs unchanged; no image fields are added to analysis JSON. The image-only
manifest does not need title, body, findings, or comparison data.

Normal analysis imports that update an existing canonical URL must leave its
image columns untouched when their input omits image metadata. Existing new-
article imports simply create null image fields. Add a regression for this
preservation rule; do not add image fields with unconditional null defaults to
an analysis upsert. A deliberate destructive dataset replacement still deletes
articles and is outside this preservation guarantee; it is not an image-update
workflow.

## 4. Shared API

Add an optional `image` to ordinary article summaries and article detail:

```json
{
  "image": {
    "url": "https://example.supabase.co/storage/v1/object/public/article-images/articles/article-id/photo-v1.webp",
    "width": 1280,
    "height": 853,
    "caption": null
  }
}
```

Return `"image": null` when none is registered. This flows through ordinary
article lists, search, Saved, publisher article pages, and embedded
`representative_article` summaries, without a new endpoint or per-image query.
The publisher directory's small headline previews retain their existing shape.
Analysis/comparison payloads and their versions remain unchanged; following a
comparison's existing article ID obtains image metadata from normal detail.

Old clients may ignore the new field. New clients accept a missing field from
older servers as no image. Malformed optional image metadata must degrade to
text-only presentation rather than invalidate an otherwise valid article or its
analysis. Keep existing visibility/auth and source-hash validation unchanged.

No read request probes Storage or a publisher, downloads image bytes on the
backend, loads article bodies just for a thumbnail, or adds an N+1 query. Image
updates do not affect representative selection, ordering, cursors, or ranking.

## 5. Android UI

- Ordinary Home/News rows, selected-publisher/article lists, search, and Saved
  may show one small trailing thumbnail using the exact row article's image.
  Preserve the compact headline hierarchy and existing whole-row destination;
  do not turn rows into large photo cards or add a separate image action.
- Reader shows one image below the article heading/metadata and before the
  stored body. Use supplied dimensions to reserve its aspect ratio before
  loading; display it without distorting/cropping the main photograph. Show a
  supplied caption quietly, outside stored article text.
- Known absent images reserve no space. Loading an existing image uses its
  reserved bounds. Failure hides the photo without an error message, broken-
  image glyph, or permanent empty tile; preserve the visible reading anchor if
  a reserved area is removed. Never block text, findings, or article navigation.
- The image is independent of the analysis toggle. Image completion must not
  resize the body or invalidate text-layout coordinates. Retest scroll-synced
  selection, comparison-focus scrolling, tutorial targets, and Reader Back.
- Compact trends, Breaking/Issue headline strips, publisher headline previews,
  and the expression-comparison sheet do not gain images. In particular, do not
  restore the removed full-article area inside the comparison sheet.
- Thumbnails that repeat the headline are decorative for accessibility; a
  meaningful supplied caption is available once in Reader. No generated image,
  stock-photo fallback, inferred caption, or duplicate interactive target.

These are planned, explicit exceptions to the current text-only UI baseline.

## 6. Cache and offline behavior

Use one shared Coil image loader with bounded memory/disk caches and decode
images at their display size. Smaller decoding reduces memory use; it does not
reduce network transfer of the delivery file, which is why preparation happens
before upload. Load visible images rather than preloading the full corpus.
Image requests must not inherit API bearer headers or Storage/DB credentials.

Add the four nullable metadata columns to Room's existing `cached_article` with
a preserving schema migration (currently version 1 to 2). Do not clear Saved,
bodies, or `cached_analysis`, add another media database, or use destructive
migration fallback. Retain image metadata through summary/detail cache upserts.
A fresh response may update the image while article `content_hash` stays the
same; do not discard verified cached analysis or treat that hash as an image
revision. Existing read freshness/refresh rules remain sufficient; there is no
new polling, push invalidation, or dataset-wide cache reset.

Image files are best-effort image-loader cache entries, not Room blobs or
guaranteed downloads. An image miss/eviction never makes a complete offline
Saved article incomplete or prevents its body/analysis opening. Do not expand
offline discovery beyond complete Saved copies or add an offline download queue.

## 7. Implementation and verification boundary

This branch records intent only: no application code, migration, bucket,
production-data update, or measured performance result is delivered here.
Implementation order is additive PostgreSQL fields and image-only registration
plus API, then Room migration/decoding and Android UI. Deploy the additive API
before distributing the image-enabled APK.

Verify the [behavioral oracles](../testing/article-images.spec.md) with local
fixtures, including image-less articles, replacement/clearing, portrait images,
failures, migration, and unchanged analysis snapshots. Then manually register a
small sample and inspect on an explicitly requested device pass before filling
the remaining dataset. No live publisher/Storage dependency belongs in CI.

References: [Supabase Storage CDN](https://supabase.com/docs/guides/storage/cdn/fundamentals),
[Coil image loaders and caches](https://coil-kt.github.io/coil/image_loaders/).
