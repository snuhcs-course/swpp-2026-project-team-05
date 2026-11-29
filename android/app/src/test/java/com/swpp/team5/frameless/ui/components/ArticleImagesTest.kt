package com.swpp.team5.frameless.ui.components

import android.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import coil3.decode.DataSource
import com.swpp.team5.frameless.data.ArticleImage
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArticleImagesTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun delayedSuccessKeepsReservedPortraitBoundsAndCaptionOutsideText() {
        val result = CompletableDeferred<Boolean>()
        val loader = loader(result)
        try {
            compose.setContent {
                Column(Modifier.width(240.dp)) {
                    ReaderArticleImage(ArticleImage("https://fixture.example/portrait.webp", 600, 900, 0, "사진 제공: 테스트"), imageLoader = loader)
                    Text("저장된 기사 본문 그대로")
                }
            }
            val before = compose.onNodeWithTag("reader-image").fetchSemanticsNode().boundsInRoot
            val bodyBefore = compose.onNodeWithText("저장된 기사 본문 그대로").fetchSemanticsNode().boundsInRoot
            assertEquals(1.5f, before.height / before.width, 0.01f)
            compose.runOnIdle { result.complete(true) }
            compose.waitForIdle()
            assertEquals(before, compose.onNodeWithTag("reader-image").fetchSemanticsNode().boundsInRoot)
            assertEquals(bodyBefore, compose.onNodeWithText("저장된 기사 본문 그대로").fetchSemanticsNode().boundsInRoot)
            compose.onNodeWithText("사진 제공: 테스트").assertExists()
        } finally { loader.shutdown() }
    }

    @Test
    fun delayedFailureRemovesEntireAreaAndReportsItsReservedHeightOnce() {
        val result = CompletableDeferred<Boolean>()
        val loader = loader(result)
        val removed = mutableListOf<Int>()
        try {
            compose.setContent {
                Column(Modifier.width(240.dp)) {
                    ReaderArticleImage(ArticleImage("https://fixture.example/landscape.webp", 1200, 800, 0),
                        onRemoved = { removed += it }, imageLoader = loader)
                    Text("읽기와 분석은 유지")
                }
            }
            val area = compose.onNodeWithTag("reader-image-area").fetchSemanticsNode().boundsInRoot.height
            val photo = compose.onNodeWithTag("reader-image").fetchSemanticsNode().boundsInRoot
            assertEquals(1.5f, photo.width / photo.height, 0.01f)
            compose.runOnIdle { result.complete(false) }
            compose.waitUntil { removed.isNotEmpty() }
            compose.onNodeWithTag("reader-image-area").assertDoesNotExist()
            compose.onNodeWithText("읽기와 분석은 유지").assertExists()
            assertEquals(listOf(area.toInt()), removed)
        } finally { loader.shutdown() }
    }

    @Test
    fun extremePortraitMetadataStaysBoundedInAScrollingReader() {
        val loader = loader(CompletableDeferred(true))
        try {
            compose.setContent {
                Column(Modifier.width(240.dp).verticalScroll(rememberScrollState())) {
                    ReaderArticleImage(ArticleImage("https://fixture.example/tall.webp", 1, Int.MAX_VALUE, 0), imageLoader = loader)
                    Text("원문은 계속 읽을 수 있음")
                }
            }
            compose.onNodeWithTag("reader-image").assertExists()
            assertEquals(with(compose.density) { 960.dp.roundToPx() },
                compose.onNodeWithTag("reader-image").fetchSemanticsNode().size.height)
            compose.onNodeWithText("원문은 계속 읽을 수 있음").assertExists()
        } finally { loader.shutdown() }
    }

    @Test
    fun imageCacheHasExplicitMemoryAndDiskBounds() {
        val loader = articleImageLoader(ApplicationProvider.getApplicationContext())
        try {
            assertEquals(24L * 1024 * 1024, loader.memoryCache!!.maxSize)
            assertEquals(80L * 1024 * 1024, loader.diskCache!!.maxSize)
        } finally { loader.shutdown() }
    }

    @Test
    fun absentImagesReserveNoUiOrCaption() {
        compose.setContent {
            Column {
                ReaderArticleImage(null)
                Text("원래 제목")
            }
        }
        compose.onNodeWithTag("reader-image").assertDoesNotExist()
        compose.onNodeWithTag("article-thumbnail").assertDoesNotExist()
        compose.onNodeWithText("원래 제목").assertExists()
    }

    private fun loader(result: CompletableDeferred<Boolean>) = ImageLoader.Builder(ApplicationProvider.getApplicationContext())
        .components {
            add(Interceptor { chain ->
                if (result.await()) SuccessResult(ColorImage(Color.BLUE), chain.request, DataSource.MEMORY)
                else ErrorResult(null, chain.request, IllegalStateException("fixture image failed"))
            })
        }.build()
}
