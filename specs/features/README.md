# Feature specifications

Feature specifications extend, but do not silently override, the core contracts
in `../product/` and `../ui/`. Give a new substantial feature its own file when
it has an independent API, data model, lifecycle, or acceptance boundary.

`news-app-features.md` currently keeps article search, saved articles, and
following sources together because they were implemented as adjacent news-app
slices and already share one reviewed history. Future unrelated features should
not be appended to that file by default.

`url-analysis-mock.md` records the removal of the former client-only bridge from
an empty search to URL ingestion. It keeps that retired UI from being restored
accidentally while leaving compatibility backend code out of scope.

`guest-offline-reading.md` defines the guest read boundary shared by Android and
Web and the deliberately bounded Android Room cache. It does not introduce a
guest server identity, backend migration, or general synchronization system.

`first-run-tutorial.md` defines the implemented Android first-launch onboarding,
first-article coach marks, and label-guide dialog. It remains separate from the
Following-sources feature and has no server-side tutorial state. Web now has
its own local onboarding/coach under `web-news-parity.md`.

`scroll-synced-analysis-peek.md` defines the Android-only reading aid that
selects a finding immediately as the reading position changes. It preserves the
existing comparison sheet and adds no backend or analysis contract. The former
top comparison preview has been removed; markers and the dock remain the entry.

`story-feed.md` defines server-side topic grouping for Android Home and News
discovery while preserving article-level search, publisher, Saved, and Reader
flows.

`article-images.md` specifies zero or more manually registered body images per
article, with ordered child metadata, positions tied to unchanged body text,
Supabase Storage delivery and Android Reader geometry/cache support.
The image-only command, detail API and preserving Room/Reader implementation
follow that contract. Section 10 adds derived discovery thumbnails and publisher
text/photo previews without duplicate cover metadata. Web now has list thumbnails;
Android Reader placement remains a separate client capability;
selected recent-article collection/registration is separate operator work.

`realtime-trends.md` defines Home's recent-read top-five topics: one
last-read row per viewer/article, a shared rank snapshot, and daily expiry
cleanup. Sparse popularity is supplemented with latest topics; Android uses
consistent list-position numbers without fabricating popularity or movement;
ordinary feed ordering is unchanged.

`article-reactions-and-home-highlights.md` defines five account-backed article
reactions, topic-level recent-24-hour Issue selection, and title-keyword-matched
two-hour Breaking headlines. It replaces the Home labels' temporary placement,
keeps readership trends separate, and adds one reaction
table rather than stored counters or a second ranking subsystem.
`home-headline-rolling.md` adds local five-second Home rotation and the bounded
top-three Issue playlist, with a static expanded trend list, fixed Issue label
and motion pause rules.

`reader-comparison-summary.md` records removal of the former top comparison
preview. The annotation dock remains in `scroll-synced-analysis-peek.md`;
`reader-editorial-ui.md` owns current comparison presentation.
`reader-expression-pair.md` retains only compatibility evidence-helper behavior.
`economic-lens.md` and `event-issue-view.md` own the reviewed analysis-context
contracts. `telemetry.md` records Firebase's conditional setup, event vocabulary,
and current portal coverage limits.

`news-loading-cache.md` defines shared, viewer-scoped Android read reuse,
complete-Saved-only offline fallback, portal section restoration and the existing
Web query cache's Saved/hash consistency. It adds no server cache service.

`account-security.md` Stage 1 implements shared login/registration limits,
backend-only database access, no-store authentication responses and Android
secure-storage/backup recovery. It adds one short-lived throttle table while
preserving bearer sessions. Stage 2 browser cookie/CSRF transport is deferred
and unimplemented. Email ownership/recovery and Google/Kakao identity exchange
are implemented under `verified-social-auth.md`; real provider/mail availability
remains configuration-dependent. The linked test specification distinguishes local
executable evidence from deployment and device checks still pending.

Current release boundaries also have dedicated specs: `account-deletion.md`,
`release-signing-hardening.md`, `article-footer-integrity.md` and the production
runtime tests in `../testing/production-runtime.spec.md`. The merged Web surface
and its explicit differences from Android are indexed in `web-news-parity.md`.

`reader-text-size.md` defines Android-only, device-local prose sizing and its
shared Reader/MY sheet, without font selection or changes to stored text.
