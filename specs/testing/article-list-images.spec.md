# Discovery image preview tests

Intent reviewed through the user's requests for discovery photos, publisher
previews and the subsequent photo-first/text-headline grouping on Home and News.
Source: [Article images §10](../features/article-images.md#10-discovery-thumbnails-and-publisher-previews).

1. Article/search/Saved summaries, topic representatives and publisher previews
   expose only their own first registered image URL, or null. Reordering/clearing
   registered images updates that projection without changing bodies, analysis,
   representative choice, cursor order or the remaining summary fields.
   Tested by: `tests.test_article_images.ArticleImageTests.test_detail_images_and_summary_thumbnails_preserve_text_and_query_bounds`.
2. Preview queries remain bounded as article/publisher/image counts increase.
   Ordinary lists/previews do not load bodies or image arrays or fetch remote
   files. Publisher previews contain at most five latest eligible articles.
   Tested by: `tests.test_article_images.ArticleImageTests.test_thumbnail_projection_is_bounded_and_publisher_previews_are_capped`.
3. Missing/null/invalid optional thumbnail fields decode as no thumbnail while
   required summary validation remains strict. Cached full images are not
   replaced by a partial summary.
   Tested by: `com.swpp.team5.frameless.data.NewsApiClientTest.summaryThumbnailsAreOptionalAndValidated`, `com.swpp.team5.frameless.data.NewsCacheTest.imageMetadataReplacementRetainsVerifiedAnalysisAndOfflineSaved`.
4. A row thumbnail is 80×60 dp regardless of source ratio. Missing and failed
   photos allocate no slot or gap; text and the row's Reader action remain.
   Tested by: `com.swpp.team5.frameless.ui.components.ArticlePreviewsTest.rowPhotosKeepUniformBoundsAndFailureReclaimsTheSlot`.
5. Publisher layouts reserve up to two photo articles and up to three different
   text headlines in stable input order, with no duplicate destinations. Zero,
   one and two photo cases allocate no invented second card. A lone photo
   candidate remains a text headline alongside the previously selected headlines. The shared layout
   is used for subscribed Home and the News publisher directory.
   Tested by: `com.swpp.team5.frameless.ui.components.ArticlePreviewsTest.publisherSelectionIsStableAndNeverRepeatsAnArticle`, `com.swpp.team5.frameless.ui.components.ArticlePreviewsTest.publisherCardsOpenTheirOwnArticlesAndKeepTitlesAfterImageFailure`.
6. Phone review checks dark/light contrast, long titles and restored list
   position. No execution is implied by test source or APK installation.
   Tip: inspect the requested layouts on the connected physical phone; no emulator or browser run is required.
7. Each fetched page is grouped in batches of up to eight stories. Photo stories
   precede text-only stories within a batch, retaining server order inside
   each partition, without loss or duplication. Photo rows always contain two cards; an odd last photo candidate remains
   in the text partition without losing its destination. Empty partitions add
   no invented content or empty grid cell.
   Tested by: `com.swpp.team5.frameless.ui.components.DiscoveryFeedTest.batchesSeparateTextAndPhotosWithoutDroppingOrDuplicatingStories`.
8. Appending a page preserves all existing rendered block keys and order,
   including partial earlier groups. Section round trips retain page boundaries;
   explicit refresh replaces them with the refreshed first page.
   Tested by: `com.swpp.team5.frameless.ui.components.DiscoveryFeedTest.appendedPagesKeepExistingBlockKeysAndOrder`, `com.swpp.team5.frameless.ui.viewmodel.NewsViewModelTest.newsSectionRoundTripKeepsPagesUntilExplicitRefresh`.
9. Both photo cells open their own representative article. A failed photo
   removes only its image and keeps its title, action and block position.
   Tested by: `com.swpp.team5.frameless.ui.components.DiscoveryFeedTest.photoBlocksOpenTheirOwnArticlesAndCollapseOnlyAFailedImage`.
10. Pagination uses actual rendered tail blocks and retains loading/error guards,
    so two-column rows cannot prevent loading the next page or trigger retry loops.
    Tested by: `com.swpp.team5.frameless.ui.components.DiscoveryFeedTest.paginationFollowsRenderedTailBlocksAndHonorsErrors`.
11. Saved stays in its supplied saved order with optional right-hand thumbnails;
    a photo-less row allocates no media slot. Both row types open their own
    article rather than entering discovery groups.
    Tested by: `com.swpp.team5.frameless.ui.components.DiscoveryFeedTest.savedRowsKeepSavedOrderAndOptionalRightHandPhotos`.
