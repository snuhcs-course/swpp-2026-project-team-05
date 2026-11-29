package com.swpp.team5.frameless.ui.components

import android.graphics.Color
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.screens.StoryFeed
import com.swpp.team5.frameless.ui.screens.NewsSavedScreen
import com.swpp.team5.frameless.ui.viewmodel.PortalDiscoveryState
import com.swpp.team5.frameless.ui.viewmodel.SavedArticlesState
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
class DiscoveryFeedTest {
    @get:Rule val compose = createComposeRule()
    private val publisher = PublisherItem("yna", "연합뉴스", null)
    private fun story(id: String, photo: Boolean = false): StorySummary {
        val article = ArticleSummary(id, publisher, "기사 $id", NewsCategory.POLITICS,
            "2026-11-29T00:00:00Z", StoredAnalysisState.READY,
            thumbnailUrl = if (photo) "https://fixture.example/$id.webp" else null)
        return StorySummary("article:$id", article, 1, listOf(publisher), article.publishedAt)
    }
    private fun List<DiscoveryFeedBlock>.stories() = flatMap {
        when (it) { is DiscoveryFeedBlock.Headline -> listOf(it.story); is DiscoveryFeedBlock.Photos -> it.stories }
    }

    @Test
    fun batchesSeparateTextAndPhotosWithoutDroppingOrDuplicatingStories() {
        for (photoCount in 0..8) {
            val input = (0..7).map { story("$it", it < photoCount) }
            val blocks = discoveryFeedBlocks(input)
            assertEquals(input.map { it.storyKey }, blocks.stories().map { it.storyKey })
            assertTrue(blocks.filterIsInstance<DiscoveryFeedBlock.Photos>().all { it.stories.size == 2 })
            assertEquals(photoCount - photoCount % 2, blocks.filterIsInstance<DiscoveryFeedBlock.Photos>().sumOf { it.stories.size })
        }
        val mixed = (0..16).map { story("$it", it % 3 != 0) }
        val expected = listOf(1, 2, 4, 5, 0, 3, 6, 7, 8, 10, 11, 13, 9, 12, 14, 15, 16).map { mixed[it] }
        assertEquals(expected, discoveryFeedBlocks(mixed).stories())
        assertTrue(discoveryFeedBlocks(emptyList()).isEmpty())
        assertEquals(1, discoveryFeedBlocks(listOf(mixed.first(), mixed.first())).stories().size)
        val invalid = story("bad").let { it.copy(representativeArticle = it.representativeArticle.copy(thumbnailUrl = "http://invalid.example/a")) }
        assertTrue(discoveryFeedBlocks(listOf(invalid)).single() is DiscoveryFeedBlock.Headline)
    }

    @Test
    fun appendedPagesKeepExistingBlockKeysAndOrder() {
        val firstPage = (0..10).map { story("$it", it % 2 == 0) }
        val nextPage = (11..23).map { story("$it", it % 2 == 0) }
        val first = discoveryFeedBlocks(firstPage, listOf(11))
        val appended = discoveryFeedBlocks(firstPage + nextPage, listOf(11, 24))
        assertEquals(first, appended.take(first.size))
        assertEquals(first.map { it.key }, appended.take(first.size).map { it.key })
        assertEquals((firstPage + nextPage).map { it.storyKey }.toSet(), appended.stories().map { it.storyKey }.toSet())
        assertEquals(24, appended.stories().size)
        assertEquals(appended, discoveryFeedBlocks(firstPage + nextPage, listOf(11, 24)))
    }

    @Test
    fun photoBlocksOpenTheirOwnArticlesAndCollapseOnlyAFailedImage() {
        val failed = CompletableDeferred<Unit>()
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
            add(Interceptor { chain ->
                if (chain.request.data.toString().endsWith("a.webp")) {
                    failed.await(); ErrorResult(null, chain.request, IllegalStateException("fixture"))
                } else SuccessResult(ColorImage(Color.BLUE), chain.request, DataSource.MEMORY)
            })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        var opened: String? = null
        try {
            compose.setContent { DiscoveryPhotos(listOf(story("a", true), story("b", true))) { opened = it } }
            compose.onNodeWithTag("discovery-photo-a").performClick()
            assertEquals("a", opened)
            compose.runOnIdle { failed.complete(Unit) }
            compose.waitUntil { compose.onAllNodesWithTag("discovery-photo-image-a", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithText("기사 a").assertExists()
            compose.onNodeWithTag("discovery-photo-image-b", useUnmergedTree = true).assertExists()
            compose.onNodeWithTag("discovery-photo-b").performClick()
            assertEquals("b", opened)
            compose.onNodeWithTag("discovery-photo-a").performClick()
            assertEquals("a", opened)
        } finally { SingletonImageLoader.reset(); loader.shutdown() }
    }

    @Test
    fun paginationFollowsRenderedTailBlocksAndHonorsErrors() {
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
            add(Interceptor { chain -> SuccessResult(ColorImage(Color.BLUE), chain.request, DataSource.MEMORY) })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        val initial = (0..23).map { story("$it", true) }
        val state = mutableStateOf(PortalDiscoveryState(newsStories = initial,
            newsPageEnds = listOf(24), newsNextCursor = "next", nextPageError = "retry required"))
        var loads = 0
        try {
            compose.setContent {
                StoryFeed(state.value, rememberLazyListState(), onRefresh = {}, onRetry = {},
                    onLoadMore = { loads++ }, onArticle = {})
            }
            compose.onNodeWithTag("news-story-feed").performScrollToIndex(11)
            compose.runOnIdle { assertEquals(0, loads); state.value = state.value.copy(nextPageError = null) }
            compose.waitForIdle()
            assertEquals(1, loads)
            compose.runOnIdle {
                state.value = state.value.copy(newsStories = initial + (24..47).map { story("$it", true) },
                    newsPageEnds = listOf(24, 48), newsNextCursor = "next2")
            }
            compose.waitForIdle()
            assertEquals(1, loads)
            compose.onNodeWithTag("news-story-feed").performScrollToIndex(23)
            compose.waitForIdle()
            assertEquals(2, loads)
        } finally { SingletonImageLoader.reset(); loader.shutdown() }
    }

    @Test
    fun savedRowsKeepSavedOrderAndOptionalRightHandPhotos() {
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext()).components {
            add(Interceptor { chain -> SuccessResult(ColorImage(Color.BLUE), chain.request, DataSource.MEMORY) })
        }.build()
        SingletonImageLoader.setUnsafe(loader)
        val first = story("first").representativeArticle
        val second = story("second", true).representativeArticle
        var opened: String? = null
        try {
            compose.setContent {
                NewsSavedScreen(SavedArticlesState(items = listOf(first, second)), rememberLazyListState(),
                    onBack = {}, onRefresh = {}, onRetry = {}, onLoadMore = {},
                    onArticle = { opened = it }, rootShell = true)
            }
            val firstRow = compose.onNodeWithTag("saved-row-first").getUnclippedBoundsInRoot()
            val secondRow = compose.onNodeWithTag("saved-row-second").getUnclippedBoundsInRoot()
            assertTrue(firstRow.top < secondRow.top)
            compose.onAllNodesWithTag("article-thumbnail", useUnmergedTree = true).assertCountEquals(1)
            val photo = compose.onNodeWithTag("article-thumbnail", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val title = compose.onNodeWithText(second.title, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(photo.left >= title.right)
            assertTrue(photo.top >= secondRow.top && photo.bottom <= secondRow.bottom)
            compose.onNodeWithTag("saved-row-first").performClick()
            assertEquals(first.id, opened)
            compose.onNodeWithTag("saved-row-second").performClick()
            assertEquals(second.id, opened)
            compose.onAllNodesWithTag("discovery-photo-first").assertCountEquals(0)
        } finally { SingletonImageLoader.reset(); loader.shutdown() }
    }
}
