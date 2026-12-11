# FrameLESS News App v1 Specification

| Field | Value |
| --- | --- |
| Status | Implemented baseline; feature-specific verification gaps remain explicit |
| Version | 1.13 |
| Date | 2026-11-25 |
| Clients | Android and Web |
| API | Django JSON API |
| Database | Supabase PostgreSQL |
| Analysis scope | Read and present already-reviewed results |

## 1. Product contract

Android uses topic-level discovery and article-level reading; Web retains
article-level category feeds over the same stored news API. An Android user scans
news topics without repeated same-event rows, opens one real publisher article
in full, and inspects
stored FrameLESS annotations. Android lets the user turn article markers on or
off; Web keeps the reviewed markers and analysis rail visible beside the
article. The annotations are prepared before the read request and stored in
PostgreSQL. Expression comparisons use only reviewed stored evidence. The
economic and event-issue views additionally expose other stored coverage under
their own feature contracts.

The ordinary user does not submit a URL and never waits for an LLM call. The main flow is:

```text
Open as a guest, or restore an existing session
        ↓
Browse Home or News topics across politics, society, and economy
        ↓
Choose a representative article, browse one publisher, or search individual articles
        ↓
Read one stored article in full
        ↓
Inspect available expression analysis
        ↓
Tap a highlighted expression
        ↓
Read its explanation and optional cross-publisher evidence
```

Stored story clusters organize discovery rows, but v1 does not expose internal
cluster IDs, a topic dashboard, raw A–G labels, bias scores, or truth scores.

`ExpressionFinding` means one reviewed, displayable result: an exact source sentence, one exact marker, one or more A–G feature categories, a user-facing explanation, and optional comparisons with sentences from other articles.

Android and Web layout, gestures, loading states, and accessibility are specified
in [`news-app-v1-ui.md`](../ui/news-app-v1-ui.md). Search, saved articles,
and followed-source behavior are specified in
[`news-app-features.md`](../features/news-app-features.md). Guest access and
Android offline reading behavior are specified in
[`guest-offline-reading.md`](../features/guest-offline-reading.md).
The Android reaction and Home highlight extension is specified in
[`article-reactions-and-home-highlights.md`](../features/article-reactions-and-home-highlights.md).
It extends the shared API without adding a Web reaction interface.

### 1.1 Required v1 functionality

- Guest access to feed, search, article detail, and stored analysis
- Registration, login, persistent session, and logout for personalized features
- Ordinary user and developer-account distinction
- Topic-grouped mixed and category discovery on Android; category article feeds on Web
- Publisher directory and publisher-specific article lists
- Account-synchronized followed sources used by Android Home
- Server-side article search across the feed-visible corpus
- Account-synchronized saved articles
- Category navigation
- Stable cursor pagination
- Full stored article title and body
- Original publisher, publication time and category; canonical source URL retained as provenance
- Stored analysis in the Reader: optional marker overlay on Android and a persistent analysis rail on Web
- Exact title/body highlights for stored findings
- Source-only finding explanations
- Optional cross-publisher comparison pages
- Internal navigation from comparison evidence to the compared article Reader
- Multiple compared publishers for one finding
- Complete loading, empty, error, and retry states
- Reviewed demonstration data loaded through a repeatable importer

### 1.2 Explicitly outside this implementation

The following designs remain valid future work, but they are not required to ship this vertical slice:

- Scheduled article collection
- Automatic semantic clustering
- LLM-based finding generation or cross-article mapping
- Re-analysis orchestration and background workers
- Embeddings and pgvector
- Cluster merge/split tools
- An administrator CMS
- Analysis history and rollback
- Article edit/version history
- I-series analysis, including I1
- Personalized ranking, recommendations, and notifications
- Session listing and password-change UI (verified recovery and Android account deletion are defined in their feature specs)
- Offline search, offline followed-story refresh, offline Saved writes, and Web offline storage
- iOS client

The legacy and staged URL-analysis submission APIs are disabled on hosted
deployments. The explicit local compatibility mode and its limits are defined
in [`link-analysis.md`](../features/link-analysis.md). The stored Reader
continues to open existing articles and comparisons, including reader-only
results outside feed/search.

Historical automatic-analysis design lessons are recorded separately in
[`cluster-analysis-pipeline-lessons.md`](../../docs/cluster-analysis-pipeline-lessons.md).
It must not complicate the v1 read APIs or client UI.

## 2. Supported content

### 2.1 Publishers

Publisher rows and feed membership come from the database; neither client
hard-codes the number of articles or publishers. Comparison-support articles
remain readable through analysis evidence without becoming ordinary feed rows.
Adding an outlet must not require a client release.

`Publisher.code` is the only stable API identifier. Use `yna` consistently; do not introduce a second `yonhap` code.

### 2.2 Categories

v1 supports:

- `POLITICS`
- `SOCIETY`
- `ECONOMY` (Web shows it as a third section; economy articles may carry the economic lens of
  `specs/features/economic-lens.md`)

An article belongs to one category and at most one story cluster in v1.

### 2.3 Stored article text

The Reader displays the exact title and extracted body stored in FrameLESS. Reporter-written decks and internal subheadings may remain in `body_text` in reading order. Images, comments, advertisements, related-link modules, and page chrome are excluded from the text-extraction contract; an image extension never cleans already-reviewed stored text.

The [article-image extension](../features/article-images.md) attaches
zero or more ordered body images to an article, outside this exact text. Their
positions refer to Unicode code-point boundaries in that article's frozen body;
unknown positions remain explicitly unplaced. Registration must not change
article/analysis identity, offsets, or the existing analysis import format.
Android Reader interleaves positioned images using a shared text-coordinate
mapping. Android discovery lists derive thumbnails from the first registered photo,
with publisher text/photo previews defined in the image extension; Web remains a text client.

The analysis offsets are valid only for the stored title/body pair. `content_hash` is SHA-256 over the UTF-8 bytes of `title + "\0" + body_text`. Importing the same canonical URL and identical content is idempotent. A different title or body for an existing canonical URL is rejected as a content conflict in v1; silently overwriting text would invalidate existing offsets.

Confirmed page footers are excluded before analysis; new reviewed manual imports
reject recognized contamination instead of rewriting supplied offsets. A separate
hash-checked, backed-up [footer maintenance](../features/article-footer-integrity.md)
may shorten a legacy snapshot only when all existing evidence remains exactly
grounded. Ordinary import immutability and all analysis relations remain intact.

Full-text display is for the internal prototype. Publisher-policy and legal review are required before public release.

## 3. Accounts and sessions

### 3.1 Account shape

Keep the existing lightweight account implementation and evolve it with a forward migration rather than introducing a second authentication framework.

`UserAccount`:

- `id`: UUID primary key
- `email`: trimmed, case-insensitive unique
- `email_verified_at`: nullable ownership proof time; legacy accounts remain null until verified
- `username`: trimmed, case-insensitive unique
- `password_hash`: Django password hasher output
- `is_developer`: boolean, false for ordinary registrations
- `created_at`, `updated_at`

The existing developer account remains `is_developer=true`. Self-registration always creates an ordinary account.

### 3.2 Registration and login rules

Registration accepts:

- email;
- username;
- password;
- password confirmation;
- email challenge ID and six-digit verification code from `/auth/email/start`.

Rules:

- normalize email and username before uniqueness checks;
- username is 3–30 Unicode word characters (letters, digits and underscore),
  including Korean and Latin letters;
- apply Django password validation with a minimum length of 10 and a maximum
  of 128 Unicode code points for new registration passwords;
- return field-specific validation errors;
- new email registration creates an account/session only after a valid, single-use email code;
- login accepts email or username plus password;
- invalid login does not reveal whether the account exists.

### 3.3 Session contract

`AuthSession` stores a random bearer token safely:

- generate at least 256 bits of randomness;
- return the raw token once;
- store only its SHA-256 hash;
- expire 30 days after issuance (`SESSION_DAYS` in the server);
- delete or invalidate it on logout;
- store the raw token in Android Keystore-backed encrypted storage.

Authenticated requests use:

```http
Authorization: Bearer <session-token>
```

Public story feeds, search, article detail, and stored analysis accept a missing bearer
session as a guest read. A valid session adds account-specific save and follow
state. Followed story reads, followed-source mutation, Saved list, Saved mutation, and
`auth/me` require a valid session. A supplied invalid token returns
`AUTH_REQUIRED` rather than silently becoming a guest request.

Password change and session listing remain outside this vertical slice. Android
account deletion is defined in [`account-deletion.md`](../features/account-deletion.md). Verified-email password recovery and Android Google/Kakao login are defined
in [`../features/verified-social-auth.md`](../features/verified-social-auth.md).
Provider identities retain this account/session model; a missing provider email
is null and social-only accounts have an unusable local password. Matching email
alone never links an existing account.

[`../features/account-security.md`](../features/account-security.md) Stage 1 adds
shared login/registration attempt limits, typed/bounded credentials, no-store
authentication responses and Android secure-storage/backup recovery. It keeps
the current bearer contract and requires its security migrations before
backend rollout. Web currently retains the bearer session in localStorage.
Browser cookie/CSRF transport was deferred and is not implemented; email
verification/recovery is specified in the separately approved ownership feature.
Existing accounts and passwords remain usable without email verification; new
email signups require it. Production provider and SMTP settings gate availability.

## 4. User experience contract

### 4.1 Discovery and article lists

Android Home and the `전체 뉴스`, `정치`, `사회`, and `경제` News sections use the
topic-grouped endpoint defined in
[`story-feed.md`](../features/story-feed.md). Topics order by their newest
eligible article in the API and use stable cursor pagination. Android presents
each fetched page in groups of up to eight, with photo cards followed by
text-only headlines, preserving order within each partition and retaining
earlier page boundaries during pagination and navigation. One topic item shows its
representative article's publisher and headline plus a quiet distinct-publisher
count. Android list rows omit publication/relative time; publication timestamps
remain in the API, ordering and full Reader. Tapping a topic opens the ordinary
Reader for that article.

`언론사`, search, and Saved remain article-level surfaces. A publisher page and
search result order articles by `(published_at DESC, id DESC)` with their
existing stable cursors.

Android News navigation is `전체 뉴스 | 언론사 | 정치 | 사회 | 경제`; it has no
`최신/팔로잉` selector. User-facing copy calls publisher follows `구독`.
Home shows public `주요 뉴스` first and a separate `구독한 언론사` section
immediately afterward. Rounded-square publisher logos select one subscribed outlet;
its articles appear directly below, loaded with the ordinary publisher filter.
Subscription coverage is never limited to the already-loaded public page.
Subscription state may select an eligible representative but never changes
analysis or comparison evidence. The tutorial entry is shown only in the
all-topics `전체 뉴스` section, with replay also available from MY.

The `언론사` section is a publisher directory. Each publisher block shows its
identity, subscription action, and previews from up to five recent articles:
up to three text headlines and a complete two-photo row. A lone photo candidate
stays as an additional text headline. The publisher opens an article-level list.
A guest subscription action keeps the
directory visible and opens a contextual Login/Create-account sheet above it.

Saved is an Android root destination. Selecting it as a guest shows an in-place
sign-in state rather than navigating immediately to Login. Reader bookmark and
publisher subscription actions use the same contextual authentication sheet;
only an explicit Login or Create-account choice starts authentication.

Analysis lifecycle remains Reader information. Discovery rows do not show raw
analysis badges, internal cluster identifiers, generated summaries, A–G codes,
finding counts, rankings, or bias/truth labels.

### 4.2 Reader

The article must remain readable regardless of analysis availability.

Common Reader behavior:

- render the exact stored title/body;
- preserve paragraph breaks;
- show publisher, publication time and category. Android does not expose an
  external-original action; canonical URLs remain stored as provenance.

Android analysis behavior:

- let the user turn marker styling on or off without changing the article or
  scroll position;
- remember that preference locally;
- fetch the article-centered analysis endpoint independently from article text.

Web analysis behavior:

- fetch the article-centered analysis endpoint when the Reader opens;
- keep the analysis rail visible beside the article;
- do not expose an analysis toggle in the implemented Web baseline.

When analysis is visible on either client:

- highlight exact markers in the title and body;
- merge overlapping markers into one tappable region with multiple labels;
- do not modify the underlying article string or scroll position;
- open the compact finding preview on Android or select the finding in the Web rail when a
  marker is tapped.

### 4.3 Analysis display states

| State | Reader behavior |
| --- | --- |
| `READY` with findings | Show verified highlights. |
| `READY` with zero findings | State that analysis completed but no displayable expression feature was confirmed. Do not call the article neutral. |
| `PARTIAL` | Show the verified subset and a non-blocking partial-results notice. |
| `NOT_STARTED`, `FAILED` | Keep the article readable and explain that analysis is unavailable. |
| `UPDATING` | If reviewed findings exist, keep them readable; otherwise show analysis as unavailable. No read request starts work. |

### 4.4 Finding preview and detail

Every finding shows:

- natural-language feature labels instead of raw A–G codes;
- the selected marker;
- its explanation.

When comparisons exist, add `같은 내용을 다른 기사에서는`:

- one proposition-level comparison overview that names the relevant publishers
  and explains the overall wording pattern once;
- one publisher per horizontal comparison page;
- at most three publisher-diverse pages;
- publisher, target title, publication time, target sentence, and highlighted target marker;
- multiple evidence sentences from one publisher remain on the same page.

Each comparison page also links to the compared article's ordinary Reader.
The Android sheet uses `이 기사 읽기` as its only article-reading action (the current
article's own page uses `이 기사로 돌아가기`). Opening the original publisher site
remains available from the ordinary Reader's title area; the sheet has no
external-original link.

The target is the existing `Article` identified by `article_id`, not a copied or
temporary comparison record. Reader navigation carries the exact stored target
marker as transient context, scrolls it into view, and keeps the original source
link available as a secondary action. Android does not add an extra navigation
notice above that article. Back synchronously restores the source
article's loaded content, scroll offset, and selected finding. A reverse link to
that immediately previous article performs the same restoration instead of
creating a duplicate `A → B → A` Reader history entry.

A comparison-support article may have no findings of its own because the
reviewed dataset is source-centered. In that case the transient comparison
marker remains visible, while the analysis area honestly reports that the
article has no displayable findings. Navigation must not synthesize a finding.

When comparisons do not exist, omit the comparison section entirely. Do not render an empty comparison container or claim that other articles lack the content.

On Android, enabled analysis with at least one displayable finding reserves one
118dp annotation dock below the article viewport. It shows the selected marker,
natural-language feature labels, up to two explanation lines, and a comparison
action only when grounded comparisons exist. It does not cover article text.
The dock is populated initially and follows eligible body findings immediately
during user scrolling; tapping a marker selects it directly until the next
qualifying user scroll. The selection and haptic rules are defined in
[`scroll-synced-analysis-peek.md`](../features/scroll-synced-analysis-peek.md).
A source-only finding never opens an empty second surface. A comparison-backed
dock opens the comparison sheet directly at maximum height. There is no middle anchor or height transition;
vertical gestures scroll the selected target article and horizontal gestures
move between publisher pages. A compact floating previous/page/next pill mirrors
the pager when multiple publishers exist without reserving article height.

For a comparison-backed finding, the expanded sheet starts at the comparison
section and does not repeat the dock's labels or explanation. A paired card on
each publisher page shows the exact current and compared expressions together,
as specified in [`reader-expression-pair.md`](../features/reader-expression-pair.md). A
single proposition-level comparison overview stays above the publisher pager;
publisher pages contain evidence rather than repeating prose explanations. Its
fixed heading provides an explicit close action without gesture instruction
copy. Specific attributed speakers may be labeled on the page they belong to;
the generic `기자 표현` label is omitted. Fixed header regions accept downward dismissal; the article body does
so only when already scrolled to its top. The sheet animates closed after release.
Material's own whole-sheet drag remains disabled to prevent competing gesture owners.
Closing the sheet preserves the selected dock and source Reader position.
Ordinary text taps do not dismiss the persistent dock; another marker tap or
qualifying user scroll may replace its finding. Back with only the dock visible
leaves Reader normally.

## 5. Database contract

The news-analysis schema originates in `server.0004_news_domain` and adds the
proposition-level overview in `server.0010_shared_proposition_overview`. Do not
add speculative job, audit, embedding, release-history, or candidate tables for
this implementation.

The implemented feature-owned extensions are `ArticleView` and the singleton
`TrendState` in migration `0014`, and `ArticleReaction` in `0015`. Their retention,
identity, constraints and aggregation rules live in
[`realtime-trends.md`](../features/realtime-trends.md) and
[`article-reactions-and-home-highlights.md`](../features/article-reactions-and-home-highlights.md).
Article reactions reference an account and article; short-lived view keys are
opaque identifiers rather than another account relationship.

### 5.1 Relationship overview

```text
UserAccount ── N AuthSession
           ├── N SavedArticle ── 1 Article
           ├── N UserPublisherFollow ── 1 Publisher
           └── N ArticleReaction ── 1 Article

ArticleView ── 1 Article        TrendState (one shared ranking row)

Publisher ── N Article ── N ExpressionFinding
                    │              │
StoryCluster ───────┘              ├─ 0..1 SharedProposition
                                   └─ N FindingComparison ── target Article
```

### 5.2 Core tables

`Publisher`

- stable unique `code`;
- Korean display name and domain;
- optional logo;
- active flag and display order.

`StoryCluster`

- internal UUID and label;
- politics/society/economy category;
- materialized analysis state, version, input hash, and analyzed time.
- optional reviewed `issue_table`, specified in `event-issue-view.md`.

`Article`

- publisher and optional cluster;
- unique canonical URL;
- exact title/body and SHA-256 content hash;
- category, publication time, visibility, timestamps.
- optional `economic_context` and `frame_context`, governed by their feature specifications.
- `is_feed_visible` controls feed/search discovery only; any visible article
  from an active publisher remains addressable by Reader and may be saved.

`ExpressionFinding`

- source article and `TITLE`/`BODY` scope;
- absolute source-sentence offsets and exact sentence text;
- absolute marker offsets and exact marker text;
- non-empty, distinct A–G category list;
- explanation and display order;
- optional shared proposition.

`SharedProposition`

- one cluster;
- one precise neutral proposition shared by the finding and all its comparisons;
- one reader-facing `comparison_overview` that explains the cross-publisher
  wording pattern once.

`FindingComparison`

- source finding and different target article in the same cluster;
- target scope, absolute sentence/marker offsets, and exact text;
- target owner and optional speaker label;
- optional pair-specific explanation and display rank. The reviewed gold import
  leaves this blank because its human-written notes summarize all publishers at once.

`SavedArticle`

- one account and one visible article from an active publisher;
- unique per `(user, article)` with a saved timestamp.

`UserPublisherFollow`

- one account and one active publisher;
- unique per `(user, publisher)` with no ranking or recommendation weight.

### 5.3 A–G feature semantics

The stored categories remain useful internal metadata and regression labels. Android translates them into plain Korean instead of displaying raw letters.

| Code | Stored feature | Suggested UI label |
| --- | --- | --- |
| A | Reporting or quotation verb that adds attitude toward the statement | 보도 태도가 드러나는 표현 |
| B | A name applied to a statement or remark | 발언을 규정하는 표현 |
| C | Action/event wording that adds agency, intent, force, responsibility, or legality | 행위를 규정하는 표현 |
| D | Meaningful degree or quantity modifier on the same dimension | 정도를 강조하는 표현 |
| E | Evaluative, emotional, or affective wording | 평가·감정이 담긴 표현 |
| F | One-sided or contested naming | 한쪽의 명명이 반영된 표현 |
| G | Modality, certainty, or categorization | 확신·범주화가 드러나는 표현 |

One marker may have multiple independently reviewed categories. This does not create multiple highlights or duplicate comparisons.

### 5.4 Persisted-data invariants

- Every finding is already reviewed and displayable.
- A finding may have zero comparisons.
- A finding with comparisons has exactly one shared proposition.
- Every shared proposition is used by at least one compared finding.
- All comparison targets belong to the source finding's cluster.
- Source and target marker text exactly match their stored offsets.
- A target sentence does not need its own finding.
- A comparison target remains a first-class article: its `article_id` opens the
  same Reader/detail endpoint used by feed articles.
- Multiple categories on one marker do not duplicate comparison rows.
- Equivalent wording or merely related sentences do not become comparison rows.

These invariants are enforced in the import/service layer and covered by tests. Do not add database triggers unless another trusted writer bypasses Django.

## 6. API contract

All new endpoints use `/api/v1`. Successful payloads are JSON. Errors use:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "사용자에게 표시할 안전한 메시지",
    "fields": {"email": "이미 사용 중인 이메일입니다."}
  },
  "request_id": "safe-request-id"
}
```

`fields` is optional. Expected error codes include `AUTH_REQUIRED`, `INVALID_CREDENTIALS`, `VALIDATION_ERROR`, `INVALID_CURSOR`, `NOT_FOUND`, `FORBIDDEN`, and `SERVER_ERROR`.

### 6.1 Authentication

- `POST /api/v1/auth/register`
- `POST /api/v1/auth/login`
- `POST /api/v1/auth/logout`
- `GET /api/v1/auth/me`
- Ownership and provider endpoints: [`../features/verified-social-auth.md`](../features/verified-social-auth.md#storage-and-api).

Registration and login return:

```json
{
  "token": "returned-once",
  "expires_at": "2026-11-30T12:00:00+09:00",
  "user": {
    "id": "uuid",
    "email": "user@example.com",
    "username": "username",
    "is_developer": false
  }
}
```

Logout is idempotent and returns HTTP 204. `me` returns only the `user` object.

### 6.2 Publishers

- `GET /api/v1/publishers`

Return active publishers in `display_order`, then name order:

```json
{"items": [{"code": "yna", "name": "연합뉴스", "logo_url": null, "is_followed": true}]}
```

This endpoint is a public read. `is_followed` is false for a guest and reflects
the account only when a valid bearer session is present.

### 6.3 Feed

- `GET /api/v1/articles`

Query parameters:

- `category=POLITICS|SOCIETY|ECONOMY`;
- `scope=ALL|FOLLOWING`;
- normalized `q` for global search;
- `include_total=0|1`, default 1. Set 0 to omit the exact search count;
- repeated `publisher=yna&publisher=mbc`;
- opaque signed `cursor`;
- `limit`, default 20 and maximum 50.

Response:

```json
{
  "items": [
    {
      "id": "uuid",
      "publisher": {"code": "yna", "name": "연합뉴스"},
      "title": "...",
      "category": "POLITICS",
      "published_at": "...",
      "analysis_state": "READY",
      "is_saved": false,
      "search_excerpt": null
    }
  ],
  "next_cursor": "opaque-or-null",
  "total_count": 27
}
```

`total_count` is an optional search-only field. By default it gives the exact result count for the same
visibility, category, publisher, and scope filters before cursor application.
Ordinary feed pages and searches with `include_total=0` omit it. Android and
Web use the count-free projection and first request the uncategorized
`All` result and request `POLITICS` or `SOCIETY` only after the user selects that
search filter. Each loaded filter owns its first page, cursor, and failure
boundary; the clients do not display result-count badges. The cursor represents
the last ranked position and is validated with Django signing. Feed payloads do
not include body or findings.

`scope=ALL`, including global search, is a public read. `scope=FOLLOWING`
requires authentication. Guest summaries use `is_saved=false`; a valid bearer
session receives the current account's value.

### 6.4 Article detail

- `GET /api/v1/articles/{article_id}`

Return publisher, title, exact body, category, publication time, original URL,
analysis state, immutable `content_hash`, and save state. The save state is false
for a guest and account-specific for a valid session. Hidden articles return
`NOT_FOUND` to ordinary users. `is_feed_visible=false` does not block detail
access: a visible comparison target from an active publisher uses this same
endpoint.

### 6.5 Article analysis

- `GET /api/v1/articles/{article_id}/analysis`

The response is projected onto the selected article. It never triggers collection or model work.

```json
{
  "state": "READY",
  "version": "cluster-pilot-reviewed-v1",
  "source_content_hash": "sha256-hex",
  "findings": [
    {
      "id": "uuid",
      "categories": ["F", "G"],
      "source": {
        "scope": "TITLE",
        "sentence": {"start": 0, "end": 31, "text": "..."},
        "marker": {"start_in_sentence": 13, "end_in_sentence": 19, "text": "..."}
      },
      "explanation": "...",
      "comparison_overview": "여러 언론사가 같은 쟁점을 어떻게 다르게 표현했는지 설명...",
      "comparison_articles": [
        {
          "article_id": "uuid",
          "publisher": {"code": "mbc", "name": "MBC"},
          "title": "...",
          "published_at": "...",
          "original_url": "https://...",
          "body": "비교 기사 전문...",
          "evidence": [
            {
              "scope": "TITLE",
              "sentence": {"start": 0, "end": 28, "text": "..."},
              "marker": {"start_in_sentence": 5, "end_in_sentence": 8, "text": "피의자"},
              "target_owner": "REPORTER",
              "target_speaker_label": null,
              "comparison_summary": ""
            }
          ]
        }
      ]
    }
  ],
  "economic": null,
  "frame": null
}
```

`economic` is `null` unless the article is an economy article with a reviewed economic lens; its shape is defined in
`specs/features/economic-lens.md`.
`frame` is `null` unless the article has a reviewed frame and its cluster a reviewed issue table; its shape is
defined in `specs/features/event-issue-view.md`.

Offset rules:

- database offsets are Unicode code-point positions in the exact stored title/body;
- API source and target `sentence.start/end` remain absolute positions in the selected title or body;
- source and target `start_in_sentence/end_in_sentence` are relative to the returned sentence text;
- Android must not normalize whitespace before applying source offsets;
- the server converts database absolute marker offsets into sentence-relative DTO offsets.

The server groups comparisons by publisher and returns at most three pages using persisted display rank, publication time, and stable article ID.

## 7. Reviewed data import

The ordinary import command accepts a normalized reviewed news dataset:

```bash
python manage.py import_news_dataset /path/to/reviewed-news.json --dry-run
python manage.py import_news_dataset /path/to/reviewed-news.json
```

It validates stored article text, hashes, offsets, cluster revisions, and the
economic/event contexts. Article fetching is optional via `--fetch-articles`;
raw model output must first be converted to the import schema. The number of
discoverable articles is determined by imported membership flags, not a fixed
30-case limit.

The legacy gold adapter uses the original 30 reviewed source cases with URLs,
related articles, A–G findings, and comparison alignments, but not complete
article bodies:

```text
server/fixtures/gold_v5/*.json
```

The legacy gold importer:

- fetches article bodies before opening a database transaction;
- validates every exact sentence and marker;
- supports a rollback-only dry run;
- stores content hashes;
- imports one cluster atomically;
- is safe to rerun with identical input;
- rejects conflicting content rather than invalidating offsets;
- removes obsolete findings/propositions/comparisons from the reviewed cluster result.

`--replace-news` is a controlled full replacement of Publisher, StoryCluster,
Article, and stored analysis rows. It preserves accounts, sessions, URL-analysis
cache, and URL-analysis history, but cascading foreign keys clear saved-article
and followed-publisher relationships. Do not use it as an ordinary incremental
content refresh.

Legacy gold-adapter examples:

```bash
python manage.py import_gold_dataset \
  server/fixtures/gold_v5 \
  --dry-run

python manage.py import_gold_dataset \
  server/fixtures/gold_v5 \
  --replace-news
```

The original 30-case evaluation fixture exercises source-only
findings, one-to-many comparison evidence, multiple categories on one marker,
and completed analyses with no forced comparisons.

## 8. Security and robustness

- Never store or log raw passwords or session tokens.
- Never log database URLs, API keys, full article bodies, or raw model output.
- Enforce every personalized boundary on the server, not only in client
  navigation; public reads follow the explicit guest contract.
- For account-aware news routes, use `Vary: Authorization` and
  `Cache-Control: private, no-store` for every viewer and handled error.
  Keep app-managed caches scoped to the viewer.
- Preserve SSRF protection when the management command fetches URLs.
- Limit request bodies and validate all enum, UUID, cursor, and filter inputs.
- Use constant-time password checks through Django hashers.
- Return safe request IDs and machine-readable error codes.
- Use `select_related`/`prefetch_related` for feed and analysis reads; avoid one query per finding/comparison.
- Keep the database password only in ignored local configuration and deployment secrets.
- Keep the implemented shared registration/login attempt limits and no-store
  auth responses in force; failures of the limiter store fail closed.
- Keep Django-managed tables and migration metadata behind the API: PostgreSQL
  RLS is enabled and PUBLIC/Supabase client-role table grants are revoked.
  Public Guest access is granted by Django, not direct database-role access.

## 9. Implementation boundaries

Prefer clear modules over speculative architecture. The existing `server` Django app may contain small focused modules such as:

```text
server/
  authentication.py
  news_queries.py
  analysis_queries.py
  api_v1.py
  news_import.py
```

Do not create a generic repository framework, job framework, event bus, CMS, audit subsystem, or plugin abstraction for v1.

Android uses the existing Kotlin/Compose stack and Web uses React with shared
versioned JSON contracts. Client DTOs are API models rather than database-shaped
objects.

### 9.1 Android reuse and separation

Reuse the existing product language and the parts of the Reader that already solve the new product's interaction problems:

- typography, colors, spacing primitives, pills, status notices, and source links;
- full-article text rendering and annotated-string highlight utilities;
- highlight hit testing and the finding-preview entry behavior;
- concise finding presentation and exact comparison-evidence highlighting;
- horizontally paged comparison articles with exact target highlighting;
- shared loading, retry, empty, and error presentation where the semantics still match.

Reuse is component-level, not contract-level. The legacy `AnalysisResult`/`ReaderResult` contract assumes one user-supplied source article and must not become the news product's domain model. Map the versioned news API DTOs into immutable feed, Reader, finding, and comparison UI models, then feed those models to extracted rendering components. Database models must not leak into Compose.

Keep these flows separate:

- the normal product route is guest or restored session → feed → Reader →
  finding preview → optional detail; sign-in is requested only for personalized
  features;
- the URL import, live-analysis loading, legacy history, and staged link
  analysis are not reachable by ordinary users;
- legacy URL analysis may remain as an isolated developer-only capability, but it must not shape feed navigation or Reader state.

The Home/News surfaces, publisher manager, saved list, registration, MY settings, and
news navigation are product surfaces. The existing legacy `ComparisonScreen` is
not reused wholesale; only focused cards, text annotation helpers, and provenance
components that match the new contract may be extracted.

Stored offsets are Unicode code-point offsets, while Kotlin `String` and Compose text ranges use UTF-16 indices. Convert offsets once in the API-to-UI mapper and validate the quoted text before rendering. A malformed range disables only that marker and is reported safely; it must never highlight a different substring.

The Android preview and detail flow deliberately avoids nested drag, paging, and
article-scroll gesture owners. It still requires Compose and physical-device
regression tests with long target articles and font scaling.

## 10. Required tests

### 10.1 Backend

- email/username normalization and duplicate handling;
- Django password hashing and invalid-login behavior;
- session creation, expiry, authenticated personalization, and idempotent logout;
- guest access for the explicit public-read endpoints and authentication for
  every personalized endpoint;
- invalid supplied credentials return `AUTH_REQUIRED` rather than guest data;
- article and analysis responses carry matching content hashes;
- story grouping, representative stability, category filters, and story cursor pagination;
- article-level publisher/search filters and stable article cursor pagination;
- hidden article behavior;
- article detail returns exact stored body;
- analysis source offsets map to the selected article;
- READY with zero findings;
- source-only finding with no comparison array items;
- one finding grouped into multiple publisher pages;
- multiple rows from one publisher grouped together;
- at most three publisher-diverse pages;
- target attribution and original URL preserved;
- malformed stored evidence fails safely instead of creating a wrong highlight;
- bounded query counts for feed and analysis reads;
- importer dry-run rollback and idempotent rerun;
- importer rejects changed body text for an existing canonical URL.

### 10.2 Android

- registration and login validation;
- session restoration, offline retention of an unexpired stored session, and
  confirmed expiry transition to guest;
- Saved-only Room fallback, account-isolated relationships, and hash-safe analysis reuse;
- Home/News/Saved/MY root navigation and News section navigation;
- initial, refresh, empty, pagination, and retry feed states;
- Reader works independently of analysis;
- analysis toggle preserves text and scroll position;
- title and body offsets open the correct finding;
- multiple labels remain one tappable marker;
- READY with zero findings;
- source-only finding has no empty comparison section;
- selecting a marker opens a compact preview before detail;
- publisher comparisons page horizontally inside the expanded sheet;
- target article content scrolls vertically;
- long text, font scaling, and screen-reader semantics.

### 10.3 End to end

1. Guest launch → public Home topic feed → search → open article → source-only finding.
2. Select a comparison-backed finding from the recorded dataset revision,
   inspect its exact source/target expressions, and open a compared article as
   a normal Reader destination. Named historical fixture stories are not a
   guarantee about the mutable production corpus.
3. Turn analysis off/on on Android without moving the Reader position; on Web,
   verify that the persistent analysis rail selects the same stored finding.
4. Sign in for Saved/publisher follows, restart the app, and restore the
   authenticated Home feed and local News section.
5. Reopen locally complete Saved articles and verified analysis offline on Android.
6. Confirm a guest or ordinary user cannot access hidden or developer-only behavior.

## 11. Definition of done

v1 is complete when:

- a guest can read public news and analysis, while a new user can register, log
  in for personalized features, remain signed in, and log out;
- configured politics, society, and economy coverage appears once per topic in
  Android discovery; Web retains its article-level feeds;
- News sections, representative selection, and topic pagination are stable;
- search, saved articles, and followed sources behave consistently on Android and Web;
- Android can reopen bounded, locally complete Saved article and analysis data
  without showing non-openable rows or adding an offline write queue;
- every visible article is readable regardless of analysis state;
- exact title/body findings render on the correct characters;
- source-only findings end without a comparison carousel;
- validated cross-publisher evidence is grouped and pageable;
- no read request starts article collection or an LLM call;
- the reviewed fixture can be loaded repeatedly and verified;
- backend, Android, Web, and end-to-end tests pass on the supported environment.
