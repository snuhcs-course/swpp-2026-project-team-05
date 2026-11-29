# Discovery image preview tests

Intent reviewed through the user's requests for right-hand news thumbnails,
Home major news, and text-plus-two-photo publisher previews.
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
   The shared row retains a 60 dp minimum height and a common top alignment
   through absent/loading/failed states. Discovery titles reserve two lines,
   keeping source metadata below the same title area with or without a photo.
   Tested by: `com.swpp.team5.frameless.ui.components.ArticlePreviewsTest.rowPhotosKeepUniformBoundsAndFailureReclaimsTheSlot`.
   Tip: the shared-component test covers row bounds and top alignment. Check
   one/two-line headlines and source baselines in the actual Home/News rows,
   including enlarged text, during physical-device review.
5. Publisher layouts reserve up to two photo articles and up to three different
   text headlines in stable input order, with no duplicate destinations. Zero,
   one and two photo cases allocate no invented second card. The shared layout
   is used for subscribed Home and the News publisher directory.
   Tested by: `com.swpp.team5.frameless.ui.components.ArticlePreviewsTest.publisherSelectionIsStableAndNeverRepeatsAnArticle`, `com.swpp.team5.frameless.ui.components.ArticlePreviewsTest.publisherCardsOpenTheirOwnArticlesAndKeepTitlesAfterImageFailure`.
6. Phone review checks dark/light contrast, long titles and restored list
   position. No execution is implied by test source or APK installation.
   Tip: inspect the requested layouts on the connected physical phone; no emulator or browser run is required.
