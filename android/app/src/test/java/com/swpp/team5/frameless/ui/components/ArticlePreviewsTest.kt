package com.swpp.team5.frameless.ui.components

import android.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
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
class ArticlePreviewsTest {
    @get:Rule val compose = createComposeRule()
    private fun teaser(id: String, photo: Boolean = false) = ArticleTeaser(id, "기사 $id",
        if (photo) "https://fixture.example/$id.webp" else null)

    @Test
    fun publisherSelectionIsStableAndNeverRepeatsAnArticle() {
        for (photos in 0..5) {
            val input = (0..4).map { teaser("$it", it < photos) }
            val result = publisherPreviewLayout(input + input)
            assertEquals(input.take(minOf(photos, 2)), result.photos)
            assertEquals(input.drop(minOf(photos, 2)).take(3), result.headlines)
            val ids = (result.headlines + result.photos).map { it.id }
            assertEquals(ids.distinct(), ids)
        }
        assertTrue(publisherPreviewLayout(emptyList()).photos.isEmpty())
    }

    @Test
    fun rowPhotosKeepUniformBoundsAndFailureReclaimsTheSlot() {
        val response = CompletableDeferred<Unit>()
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
            add(Interceptor { chain -> response.await(); ErrorResult(null, chain.request, IllegalStateException("fixture")) })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        val url = mutableStateOf<String?>(null)
        var opened = 0
        try {
            compose.setContent {
                Column(Modifier.width(300.dp).testTag("row").clickable { opened++ }) {
                    ArticleRowContent(url.value) { Text("기사 제목", Modifier.fillMaxWidth().testTag("headline")) }
                }
            }
            compose.onNodeWithTag("article-thumbnail", useUnmergedTree = true).assertDoesNotExist()
            val full = compose.onNodeWithTag("headline", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val fullWidth = full.right - full.left
            val rowBefore = compose.onNodeWithTag("row").getUnclippedBoundsInRoot()
            assertEquals(60f, (rowBefore.bottom - rowBefore.top).value, 0.5f)
            compose.runOnIdle { url.value = "https://fixture.example/portrait.webp" }
            val photo = compose.onNodeWithTag("article-thumbnail", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertEquals(80f, (photo.right - photo.left).value, 0.5f)
            assertEquals(60f, (photo.bottom - photo.top).value, 0.5f)
            val loadingTitle = compose.onNodeWithTag("headline", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertEquals(full.top, loadingTitle.top)
            assertEquals(rowBefore, compose.onNodeWithTag("row").getUnclippedBoundsInRoot())
            compose.runOnIdle { response.complete(Unit) }
            compose.waitUntil { compose.onAllNodesWithTag("article-thumbnail", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
            val restored = compose.onNodeWithTag("headline", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertEquals(fullWidth, restored.right - restored.left)
            assertEquals(full.top, restored.top)
            assertEquals(rowBefore, compose.onNodeWithTag("row").getUnclippedBoundsInRoot())
            compose.onNodeWithTag("row").performClick()
            assertEquals(1, opened)
        } finally { SingletonImageLoader.reset(); loader.shutdown() }
    }

    @Test
    fun publisherCardsOpenTheirOwnArticlesAndKeepTitlesAfterImageFailure() {
        val response = CompletableDeferred<Unit>()
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
            add(Interceptor { chain ->
                if (chain.request.data.toString().endsWith("b.webp")) {
                    response.await(); ErrorResult(null, chain.request, IllegalStateException("fixture"))
                } else SuccessResult(ColorImage(Color.BLUE), chain.request, DataSource.MEMORY)
            })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        var opened: String? = null
        try {
            compose.setContent { PublisherArticleGroup(listOf(teaser("a"), teaser("b", true), teaser("c"),
                teaser("d", true), teaser("e")), onArticle = { opened = it }) }
            compose.onNodeWithTag("publisher-photo-b").performClick()
            assertEquals("b", opened)
            compose.runOnIdle { response.complete(Unit) }
            compose.waitUntil { compose.onAllNodesWithTag("publisher-photo-image-b", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithText("기사 b").assertExists()
            compose.onNodeWithTag("publisher-photo-d").performClick()
            assertEquals("d", opened)
            compose.onAllNodesWithText("기사 b").assertCountEquals(1)
        } finally { SingletonImageLoader.reset(); loader.shutdown() }
    }
}
