package com.swpp.team5.frameless.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.swpp.team5.frameless.data.local.FrameLESSDatabase
import com.swpp.team5.frameless.ui.screens.ReaderBodyBlock
import com.swpp.team5.frameless.ui.screens.readerBodyBlocks
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArticleBodyFormattingTest {
    private val body = "😀요약\n\n기사 문장.\n\n사진 설명\n\n끝"
    private val captionStart = body.codePointCount(0, body.indexOf("사진 설명"))
    private val formats = listOf(ArticleBodyRange(ArticleBodyKind.SUMMARY, 0, 3),
        ArticleBodyRange(ArticleBodyKind.CAPTION, captionStart, captionStart + 5))
    private val photo = ArticleImage("https://example.supabase.co/photo.webp", 1200, 800, 3)

    @Test fun decoderAndCachePreserveCodePointRanges() = runBlocking {
        assertEquals(formats, decodeBodyFormatting(JSONArray(encodeBodyFormatting(formats)), body))
        for (raw in listOf("null", "[{\"kind\":\"SUMMARY\",\"start\":true,\"end\":3}]",
            "[{\"kind\":\"OTHER\",\"start\":0,\"end\":3}]",
            "[{\"kind\":\"SUMMARY\",\"start\":-1,\"end\":3}]",
            "[{\"kind\":\"SUMMARY\",\"start\":0,\"end\":999}]")) {
            val value = if (raw == "null") null else JSONArray(raw)
            assertEquals(emptyList<ArticleBodyRange>(), decodeBodyFormatting(value, body))
        }
        val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FrameLESSDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val cache = NewsCache(ApplicationProvider.getApplicationContext(), database)
            val article = ArticleDetail("format", PublisherItem("yna", "연합뉴스", null), "제목", body,
                NewsCategory.POLITICS, "2026-11-30T00:00:00Z", "https://example.com/a", StoredAnalysisState.READY,
                contentHash = "source-hash", images = listOf(photo), bodyFormatting = formats)
            cache.storeArticle(article)
            cache.setSaved("reader", article.id, true)
            assertTrue(cache.storeAnalysis(article, decodeArticleAnalysis("""{"state":"READY","version":"v1",
                "source_content_hash":"source-hash","findings":[]}""")))
            assertEquals(formats, cache.article(article.id)!!.bodyFormatting)
            assertEquals(listOf(photo), cache.article(article.id)!!.images)
            assertEquals("v1", cache.analysis(article)!!.version)
            assertEquals(article.id, cache.offlineSavedArticles("reader")!!.items.single().id)
            cache.storeArticle(article.copy(bodyFormatting = emptyList()))
            assertEquals(emptyList<ArticleBodyRange>(), cache.article(article.id)!!.bodyFormatting)
            assertEquals("v1", cache.analysis(article)!!.version)
        } finally { database.close() }
    }

    @Test fun formattedBlocksKeepSourceCoordinatesAcrossImages() {
        val blocks = readerBodyBlocks(body, listOf(photo), formats)
        val texts = blocks.filterIsInstance<ReaderBodyBlock.Text>()
        assertEquals(body, texts.joinToString("") { body.substring(it.start, it.end) })
        val summary = texts.single { it.isSummary }
        assertEquals("😀요약", body.substring(summary.displayStart, summary.displayEnd))
        assertEquals(4, summary.displayEnd)
        val caption = texts.single { it.isCaption }
        assertEquals("사진 설명", body.substring(caption.displayStart, caption.displayEnd))
        assertEquals(photo, blocks.filterIsInstance<ReaderBodyBlock.Photo>().single().image)
        assertTrue(blocks.indexOf(summary) < blocks.indexOfFirst { it is ReaderBodyBlock.Photo })
    }
}
