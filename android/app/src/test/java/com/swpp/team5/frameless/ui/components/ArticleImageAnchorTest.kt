package com.swpp.team5.frameless.ui.components

import android.graphics.Color
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.screens.NewsReaderScreen
import com.swpp.team5.frameless.ui.viewmodel.ArticleReaderState
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(coil3.annotation.DelicateCoilApi::class)
class ArticleImageAnchorTest {
    @get:Rule val compose = createComposeRule()
    private val publisher = PublisherItem("yna", "연합뉴스", null)
    private fun image(index: Int, offset: Int?) = ArticleImage("https://fixture.example/$index.webp", 1200, 400, offset, "사진 $index")
    private fun detail(body: String, images: List<ArticleImage>) = ArticleDetail("a1", publisher, "기사 제목", body,
        NewsCategory.POLITICS, "2026-11-29T00:00:00Z", "https://example.com/a1", StoredAnalysisState.READY,
        contentHash = "a".repeat(64), images = images)

    @Test
    fun allPositionedPhotosLoadOnEntryAndSplitMarkerTapsKeepTheSameFinding() {
        val body = "첫 기사는 강하게 대응한다고 전했다.\n다음 문단이다."
        val split = body.indexOf("강하게") + 1
        val requests = mutableListOf<String>()
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
            add(Interceptor { chain ->
                requests += chain.request.data.toString()
                SuccessResult(ColorImage(Color.BLUE), chain.request, DataSource.MEMORY)
            })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        try {
            val article = detail(body, listOf(image(0, 0), image(1, split), image(2, body.length), image(3, null)))
            val markerStart = body.indexOf("강하게")
            val finding = FindingUi("f-body", listOf("C"), "BODY", TextRange(0, body.length), body,
                TextRange(markerStart, markerStart + 3), "강하게", "강도를 강조하는 표현", "", emptyList())
            compose.setContent {
                NewsReaderScreen(ArticleReaderState(articleId = article.id, article = article,
                    analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "test", listOf(finding))),
                    onBack = {}, onRetry = {}, onAnalysisEnabled = {}, onToggleSaved = { _, _ -> },
                    savedPending = false, saveError = null)
            }
            compose.waitUntil { requests.distinct().size == 3 }
            assertEquals((0..2).map { image(it, 0).url }.toSet(), requests.toSet())
            compose.onNodeWithText("사진 3").assertDoesNotExist()
            for (fragment in listOf(body.substring(0, split), body.substring(split))) {
                val node = compose.onNodeWithText(fragment).performScrollTo()
                val layouts = mutableListOf<TextLayoutResult>()
                node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                val markerOffset = if (fragment.startsWith("하게")) 0 else fragment.indexOf("강")
                node.performTouchInput { click(layouts.single().getBoundingBox(markerOffset).center) }
                compose.onNodeWithText("강도를 강조하는 표현", substring = true).assertExists()
            }
        } finally {
            SingletonImageLoader.reset()
            loader.shutdown()
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun photoBoundarySpacingIsCompactAndFindingTargetsKeepTheirSourceOffsets() {
        val paragraphText = "본문의 관련 내용을 충분히 검토한 뒤 강하게 대응한다고 전했다."
        val body = "요약입니다.\n\n\n\n\n\n\n$paragraphText"
        val split = body.indexOf("본문") - 2
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
            add(Interceptor { chain -> SuccessResult(ColorImage(Color.BLUE), chain.request, DataSource.MEMORY) })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        try {
            val article = detail(body, listOf(image(0, split)))
            val markerStart = body.indexOf("강하게")
            val finding = FindingUi("f-body", listOf("C"), "BODY", TextRange(body.indexOf("본문"), body.length),
                body.substring(body.indexOf("본문")), TextRange(markerStart, markerStart + 3), "강하게",
                "강도를 강조하는 표현", "", emptyList())
            val summaryFinding = FindingUi("f-summary", listOf("C"), "BODY", TextRange(0, "요약입니다.".length),
                "요약입니다.", TextRange(0, 2), "요약", "요약의 첫 분석", "", emptyList())
            compose.setContent {
                NewsReaderScreen(ArticleReaderState(articleId = article.id, article = article,
                    analysis = ArticleAnalysisUi(StoredAnalysisState.READY, "test", listOf(summaryFinding, finding))),
                    onBack = {}, onRetry = {}, onAnalysisEnabled = {}, onToggleSaved = { _, _ -> },
                    savedPending = false, saveError = null)
            }
            val summaryBounds = compose.onNodeWithText("요약입니다.").getUnclippedBoundsInRoot()
            val photoBounds = compose.onNodeWithTag("reader-image").getUnclippedBoundsInRoot()
            assertEquals(12f, (photoBounds.top - summaryBounds.bottom).value, 0.5f)
            val paragraph = compose.onNodeWithText(paragraphText).performScrollTo()
            compose.onNodeWithText("요약의 첫 분석").assertExists()
            val layouts = mutableListOf<TextLayoutResult>()
            paragraph.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val localMarker = paragraphText.indexOf("강하게")
            assertEquals("f-body", layouts.single().layoutInput.text
                .getStringAnnotations("finding", localMarker, localMarker + 1).single().item)
            val tap = layouts.single().getBoundingBox(localMarker).center
            assertTrue(layouts.single().getOffsetForPosition(tap) in localMarker until localMarker + 3)
            paragraph.performTouchInput { click(tap) }
            compose.onNodeWithText("강도를 강조하는 표현", substring = true).assertExists()
        } finally { SingletonImageLoader.reset(); loader.shutdown() }
    }

    @Test
    fun sameHashMetadataReflowPreservesTheLogicalReadingPosition() {
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
            add(Interceptor { chain -> SuccessResult(ColorImage(Color.BLUE), chain.request, DataSource.MEMORY) })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        var anchor: ReaderTextAnchor? = null
        try {
            val body = (0..35).joinToString("\n\n") { "문단 $it. 기사 본문은 바뀌지 않습니다." }
            val article = detail(body, emptyList())
            val current = mutableStateOf(article)
            compose.setContent {
                NewsReaderScreen(ArticleReaderState(articleId = article.id, article = current.value),
                    onBack = {}, onRetry = {}, onAnalysisEnabled = {}, onToggleSaved = { _, _ -> },
                    savedPending = false, saveError = null, onReadingAnchor = { anchor = it })
            }
            compose.onNodeWithTag("article-reader-scroll").performTouchInput { swipeUp() }
            compose.waitForIdle()
            val before = anchor!!
            compose.runOnIdle { current.value = article.copy(images = listOf(image(0, 0))) }
            compose.waitForIdle()
            assertEquals(before.offset, anchor!!.offset)
            assertEquals(before.viewportY, anchor!!.viewportY, 2f)
        } finally { SingletonImageLoader.reset(); loader.shutdown() }
    }

    @Test
    fun failuresAboveTheViewportPreserveReadingAnchorAndDoNotHideSiblingPhotos() {
        val first = CompletableDeferred<Boolean>()
        val second = CompletableDeferred<Boolean>()
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
            add(Interceptor { chain ->
                val succeeded = when (chain.request.data.toString()) {
                    image(0, 0).url -> first.await()
                    image(1, 0).url -> second.await()
                    else -> true
                }
                if (succeeded) SuccessResult(ColorImage(Color.BLUE), chain.request, DataSource.MEMORY)
                else ErrorResult(null, chain.request, IllegalStateException("fixture"))
            })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        var anchor: ReaderTextAnchor? = null
        try {
            val paragraphs = (0..20).map { "문단 $it. 원문과 분석은 그대로 유지합니다.\n\n" }
            val body = paragraphs.joinToString("")
            val split = paragraphs.take(8).joinToString("").length
            val article = detail(body, listOf(image(0, 0), image(1, split), image(2, body.length)))
            compose.setContent {
                NewsReaderScreen(ArticleReaderState(articleId = article.id, article = article),
                    onBack = {}, onRetry = {}, onAnalysisEnabled = {}, onToggleSaved = { _, _ -> },
                    savedPending = false, saveError = null, onReadingAnchor = { anchor = it })
            }
            compose.onNodeWithText(body.substring(split).trimEnd()).performScrollTo()
            compose.waitForIdle()
            val before = anchor!!
            compose.runOnIdle { first.complete(false); second.complete(false) }
            compose.waitUntil { compose.onAllNodesWithText("사진 0").fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodesWithText("사진 1").fetchSemanticsNodes().isEmpty() }
            compose.waitForIdle()
            assertEquals(before.offset, anchor!!.offset)
            assertEquals(before.viewportY, anchor!!.viewportY, 2f)
            compose.onNodeWithText("사진 2").assertExists()
            compose.onNodeWithText(body.substring(split).trimEnd()).assertExists()
        } finally {
            SingletonImageLoader.reset()
            loader.shutdown()
        }
    }
}
