package com.swpp.team5.frameless.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.swpp.team5.frameless.data.local.CachedAnalysisEntity
import com.swpp.team5.frameless.data.local.FrameLESSDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NewsCacheTest {
    private lateinit var database: FrameLESSDatabase
    private lateinit var cache: NewsCache
    private val publisher = PublisherItem("yna", "연합뉴스", null)
    private val summary = ArticleSummary(
        id = "a1",
        publisher = publisher,
        title = "정책 추진",
        category = NewsCategory.POLITICS,
        publishedAt = "2026-11-14T12:00:00+09:00",
        analysisState = StoredAnalysisState.READY
    )
    private val detail = ArticleDetail(
        id = summary.id,
        publisher = publisher,
        title = summary.title,
        body = "정책을 전격 추진한다.",
        category = summary.category,
        publishedAt = summary.publishedAt,
        originalUrl = "https://example.com/a1",
        analysisState = StoredAnalysisState.READY,
        contentHash = "hash-a1"
    )

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FrameLESSDatabase::class.java
        ).allowMainThreadQueries().build()
        cache = NewsCache(ApplicationProvider.getApplicationContext(), database)
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun imageMetadataReplacementRetainsVerifiedAnalysisAndOfflineSaved() = runBlocking {
        val photos = listOf(ArticleImage("https://example.supabase.co/photo-v1.webp", 1280, 853, 0, "사진"),
            ArticleImage("https://example.supabase.co/photo-two.webp", 800, 1000, 5),
            ArticleImage("https://example.supabase.co/unplaced.webp", 800, 600, null))
        cache.storeArticle(detail.copy(images = photos))
        cache.storeAnalysis(detail, validAnalysis(detail))
        cache.setSaved("user-a", detail.id, true)
        val analysisBefore = database.newsCacheDao().analysis(detail.id)
        cache.storeSavedPage("user-a", ArticlePage(listOf(summary), null), replace = false)
        assertEquals(photos, cache.article(detail.id)!!.images) // summaries never erase detail images
        val updated = photos.map { it.copy(url = it.url.replace("v1", "v2"), caption = null) }
        cache.storeArticle(detail.copy(images = updated))
        assertEquals(updated, cache.article(detail.id)!!.images)
        assertEquals(analysisBefore.payloadJson, database.newsCacheDao().analysis(detail.id).payloadJson)
        assertEquals(analysisBefore.cachedAt, database.newsCacheDao().analysis(detail.id).cachedAt)
        assertTrue(cache.analysis(detail) != null)
        assertTrue(cache.offlineSavedArticles("user-a")!!.items.isNotEmpty())
        assertEquals(updated.first().url, cache.offlineSavedArticles("user-a")!!.items.single().thumbnailUrl)
        cache.storeArticle(detail.copy(images = emptyList()))
        assertTrue(cache.article(detail.id)!!.images.isEmpty())
        assertTrue(cache.offlineSavedArticles("user-a")!!.items.isNotEmpty())
        assertTrue(cache.analysis(detail) != null)
    }

    @Test
    fun confirmedDeletionRemovesDetailAnalysisAndTheActiveSavedRelation() = runBlocking {
        cache.storeArticle(detail)
        cache.storeAnalysis(detail, validAnalysis(detail))
        cache.setSaved("user-a", detail.id, true)
        cache.setSaved("user-b", detail.id, true)
        cache.removeArticle(detail.id, "user-a")
        assertNull(cache.article(detail.id))
        assertNull(cache.analysis(detail))
        assertFalse(cache.isSaved("user-a", detail.id))
        assertTrue(cache.isSaved("user-b", detail.id))
        assertNull(cache.offlineSavedArticles("user-b"))
    }

    @Test
    fun savedSummaryRefreshPreservesPreviouslyCachedDetail() = runBlocking {
        cache.storeArticle(detail)
        cache.storeSavedPage(
            "user-a",
            ArticlePage(listOf(summary.copy(title = "수정된 제목", isSaved = true)), null),
            replace = true
        )

        val restored = cache.article(summary.id)
        assertEquals("수정된 제목", restored?.title)
        assertEquals(detail.body, restored?.body)
        assertEquals(detail.contentHash, restored?.contentHash)
    }

    @Test
    fun analysisIsReusedOnlyForTheMatchingArticleHash() = runBlocking {
        cache.storeArticle(detail)
        val raw = """{
          "state":"READY","version":"reviewed-v1","source_content_hash":"hash-a1",
          "findings":[]
        }"""
        cache.storeAnalysis(
            detail,
            ApiArticleAnalysis(
                StoredAnalysisState.READY,
                "reviewed-v1",
                emptyList(),
                sourceContentHash = "hash-a1",
                rawJson = raw
            )
        )

        assertEquals("reviewed-v1", cache.analysis(detail)?.version)
        assertEquals(detail.body, cache.freshArticle(detail.id, 300_000)?.body)
        assertEquals("reviewed-v1", cache.freshAnalysis(detail, 300_000)?.version)
        assertNull(cache.freshArticle(detail.id, 0))
        assertNull(cache.freshAnalysis(detail, 0))
        assertEquals("reviewed-v1", cache.analysis(detail)?.version) // Expiry is not deletion.
        assertNull(cache.analysis(detail.copy(contentHash = "different-hash")))
    }

    @Test
    fun savedSummaryRefreshPreservesVerifiedAnalysisState() = runBlocking {
        cache.storeArticle(detail)
        cache.storeAnalysis(detail, validAnalysis(detail))
        cache.storeSavedPage(
            "user-a",
            ArticlePage(
                listOf(
                    summary.copy(
                        analysisState = StoredAnalysisState.NOT_STARTED,
                        isSaved = true
                    )
                ),
                null
            ),
            replace = true
        )

        assertEquals(
            StoredAnalysisState.READY.name,
            database.newsCacheDao().article(detail.id).analysisState
        )
        assertEquals(detail.id, cache.offlineSavedArticles("user-a")!!.items.single().id)
    }

    @Test
    fun invalidAnalysisDoesNotOverwriteTheLastGroundedCopy() = runBlocking {
        cache.storeArticle(detail)
        val validRaw = """{
          "state":"READY","version":"valid","source_content_hash":"hash-a1",
          "findings":[]
        }"""
        val invalidRaw = """{
          "state":"READY","version":"invalid","source_content_hash":"hash-a1",
          "findings":[{
            "id":"f1","categories":["E"],"explanation":"설명",
            "comparison_overview":"","comparison_articles":[],
            "source":{"scope":"BODY",
              "sentence":{"start":0,"end":99,"text":"존재하지 않는 문장"},
              "marker":{"start_in_sentence":0,"end_in_sentence":2,"text":"존재"}}
          }]
        }"""
        cache.storeAnalysis(
            detail,
            ApiArticleAnalysis(
                StoredAnalysisState.READY, "valid", emptyList(), "hash-a1", validRaw
            )
        )
        cache.storeAnalysis(
            detail,
            ApiArticleAnalysis(
                StoredAnalysisState.READY, "invalid", emptyList(), "hash-a1", invalidRaw
            )
        )

        assertEquals("valid", cache.analysis(detail)?.version)
    }

    @Test
    fun nonReadyAnalysisDoesNotBecomeAnOfflineCopy() = runBlocking {
        cache.storeArticle(detail)
        val raw = """{
          "state":"FAILED","version":"failed-v1",
          "source_content_hash":"hash-a1","findings":[]
        }"""

        val stored = cache.storeAnalysis(
            detail,
            ApiArticleAnalysis(
                StoredAnalysisState.FAILED,
                "failed-v1",
                emptyList(),
                sourceContentHash = "hash-a1",
                rawJson = raw
            )
        )

        assertFalse(stored)
        assertNull(cache.analysis(detail))
    }

    @Test
    fun savedSnapshotsAreIsolatedAndClearedPerUser() = runBlocking {
        cache.storeArticle(detail)
        cache.storeAnalysis(detail, validAnalysis(detail))
        val savedPage = ArticlePage(
            listOf(summary.copy(isSaved = true, savedAt = "2026-11-14T03:00:00Z")),
            null
        )
        cache.storeSavedPage("user-a", savedPage, replace = true)
        cache.storeSavedPage("user-b", savedPage, replace = true)

        assertTrue(cache.isSaved("user-a", detail.id))
        assertFalse(cache.isSaved("user-c", detail.id))
        assertTrue(cache.offlineSavedArticles("user-a")!!.items.single().isSaved)
        cache.clearSaved("user-a")
        assertFalse(cache.isSaved("user-a", detail.id))
        assertNull(cache.offlineSavedArticles("user-a"))
        assertFalse(cache.offlineSavedArticles("user-b")!!.items.isEmpty())
    }

    @Test
    fun offlineSavedQueryRequiresRelationshipDetailAndMatchingAnalysis() = runBlocking {
        val complete = detail.copy(
            id = "complete",
            analysisState = StoredAnalysisState.NOT_STARTED,
            contentHash = "hash-complete"
        )
        val detailOnly = detail.copy(id = "detail-only", contentHash = "hash-detail")
        val mismatched = detail.copy(id = "mismatched", contentHash = "hash-current")
        val society = detail.copy(
            id = "society",
            category = NewsCategory.SOCIETY,
            contentHash = "hash-society"
        )
        cache.storeSavedPage(
            "user-a",
            ArticlePage(
                listOf(complete, detailOnly, mismatched, society).map { article ->
                    summary.copy(
                        id = article.id,
                        category = article.category,
                        analysisState = article.analysisState,
                        isSaved = true,
                        savedAt = "2026-11-14T03:00:00Z"
                    )
                } + summary.copy(id = "summary-only", isSaved = true),
                null
            ),
            replace = true
        )
        for (article in listOf(complete, detailOnly, mismatched, society)) {
            cache.storeArticle(article)
        }
        cache.storeAnalysis(complete, validAnalysis(complete))
        cache.storeAnalysis(society, validAnalysis(society))
        database.newsCacheDao().upsertAnalysis(
            CachedAnalysisEntity("mismatched", "{}", "old", "old-hash", 1L)
        )

        assertEquals(
            listOf("complete"),
            cache.offlineSavedArticles("user-a", NewsCategory.POLITICS)!!.items.map { it.id }
        )
        assertEquals(
            setOf("complete", "society"),
            cache.offlineSavedArticles("user-a")!!.items.map { it.id }.toSet()
        )
        assertNull(cache.offlineSavedArticles("user-b"))
    }

    private fun validAnalysis(article: ArticleDetail): ApiArticleAnalysis {
        val raw = """{
          "state":"READY","version":"reviewed-v1",
          "source_content_hash":"${article.contentHash}","findings":[]
        }"""
        return ApiArticleAnalysis(
            StoredAnalysisState.READY,
            "reviewed-v1",
            emptyList(),
            sourceContentHash = article.contentHash,
            rawJson = raw
        )
    }
}
