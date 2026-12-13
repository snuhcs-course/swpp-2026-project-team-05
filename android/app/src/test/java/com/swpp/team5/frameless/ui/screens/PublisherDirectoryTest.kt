package com.swpp.team5.frameless.ui.screens

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import com.swpp.team5.frameless.ui.viewmodel.NewsSection
import com.swpp.team5.frameless.ui.viewmodel.PortalDiscoveryState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import android.graphics.Canvas
import android.graphics.Bitmap
import java.io.File
import androidx.compose.ui.unit.dp

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h760dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PublisherDirectoryTest {
    @get:Rule val compose = createComposeRule()
    private val publishers = listOf(
        PublisherItem("yna", "연합뉴스", null, true, followOrder = 1),
        PublisherItem("mbc", "MBC", null, true, followOrder = 0),
        PublisherItem("donga", "동아일보", null)
    )

    @Test fun directoryFiltersAndReturnsFromPublisherDetail() {
        val state = mutableStateOf(PortalDiscoveryState(newsSection = NewsSection.PUBLISHERS))
        val many = publishers + (0..15).map { PublisherItem("extra$it", "가상 언론사 %02d".format(it), null) }
        compose.setContent { FrameLESSTheme {
            PortalNewsScreen(state.value, many, null, rememberLazyListState(),
                onSection = {}, onSearch = {}, onTutorial = {}, onRefresh = {}, onRetry = {},
                onLoadMore = {}, onArticle = {}, onPublisher = { state.value = state.value.copy(activePublisher = it) },
                onPublisherBack = { state.value = state.value.copy(activePublisher = null) },
                onPublisherRetry = {}, onPublisherLoadMore = {}, onSubscription = { _, _ -> })
        } }
        val all = compose.onNodeWithTag("publisher-filter-ALL")
        val subscribed = compose.onNodeWithTag("publisher-filter-SUBSCRIBED")
        all.assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("publisher-directory-results").performScrollToNode(hasTestTag("publisher-block-donga"))
        val allTop = compose.onNodeWithTag("publisher-block-donga").fetchSemanticsNode().boundsInRoot.top
        subscribed.performClick().assertIsSelected()
        compose.onNodeWithTag("publisher-block-donga").assertDoesNotExist()
        val mbc = compose.onNodeWithTag("publisher-block-mbc").fetchSemanticsNode().boundsInRoot.top
        val yna = compose.onNodeWithTag("publisher-block-yna").fetchSemanticsNode().boundsInRoot.top
        check(mbc < yna)
        compose.onNodeWithContentDescription("MBC 기사 보기").performClick()
        compose.onNodeWithContentDescription("언론사 목록으로 돌아가기").performClick()
        subscribed.assertIsSelected()
        compose.onNodeWithTag("publisher-block-mbc").assertIsDisplayed()
        all.performClick()
        compose.onNodeWithTag("publisher-block-donga").assertIsDisplayed()
        assertEquals(allTop, compose.onNodeWithTag("publisher-block-donga").fetchSemanticsNode().boundsInRoot.top, 1f)
    }

    @Test fun directorySearchCombinesWithFilterAndPersistsThroughPublisherDetail() {
        val state = mutableStateOf(PortalDiscoveryState(newsSection = NewsSection.PUBLISHERS))
        var articleSearchClicks = 0
        compose.setContent { FrameLESSTheme {
            PortalNewsScreen(state.value, publishers, null, rememberLazyListState(),
                onSection = {}, onSearch = { articleSearchClicks++ }, onTutorial = {}, onRefresh = {},
                onRetry = {}, onLoadMore = {}, onArticle = {},
                onPublisher = { state.value = state.value.copy(activePublisher = it) },
                onPublisherBack = { state.value = state.value.copy(activePublisher = null) },
                onPublisherRetry = {}, onPublisherLoadMore = {}, onSubscription = { _, _ -> })
        } }
        val search = compose.onNodeWithTag("publisher-directory-query")
        search.assertHeightIsAtLeast(48.dp).assertIsNotFocused().performTextReplacement(" m ")
        compose.onNodeWithTag("publisher-block-mbc").assertIsDisplayed()
        compose.onNodeWithTag("publisher-block-yna").assertDoesNotExist()
        compose.onNodeWithTag("publisher-filter-SUBSCRIBED").performClick()
        search.performTextReplacement("동")
        compose.onNodeWithText("일치하는 언론사가 없어요").assertIsDisplayed()
        compose.onNodeWithTag("publisher-filter-ALL").performClick()
        compose.onNodeWithContentDescription("동아일보 기사 보기").performClick()
        compose.onNodeWithContentDescription("언론사 목록으로 돌아가기").performClick()
        search.assertTextContains("동")
        compose.onNodeWithTag("publisher-block-mbc").assertDoesNotExist()
        compose.onNodeWithContentDescription("언론사 검색어 지우기").performClick()
        compose.onNodeWithTag("publisher-block-mbc").assertExists()
        compose.onNodeWithContentDescription("기사 검색").performClick()
        compose.runOnIdle { assertEquals(1, articleSearchClicks) }
    }

    @Test fun directoryControlsFitBothThemes() {
        val dark = mutableStateOf(false)
        lateinit var root: android.view.View
        compose.setContent { FrameLESSTheme(darkTheme = dark.value) {
            val view = LocalView.current
            SideEffect { root = view.rootView }
            PortalFollowedPublishersScreen(publishers, onBack = {}, onToggle = { _, _ -> })
        } }
        fun capture(name: String) {
            val file = File("build/reports/publisher-ui/$name.png")
            file.parentFile!!.mkdirs()
            compose.runOnIdle {
                val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                root.draw(Canvas(bitmap))
                file.outputStream().use { stream -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream) }
                bitmap.recycle()
            }
        }
        compose.onNodeWithTag("publisher-filter-ALL").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("가나다순").assertIsDisplayed()
        capture("management-light")
        compose.onNodeWithTag("publisher-filter-SUBSCRIBED").performClick()
        compose.runOnIdle { dark.value = true }
        compose.onNodeWithText("구독한 순서").assertIsDisplayed()
        capture("management-dark")
    }

    @Test fun managementSearchCombinesWithSubscriptionFilter() {
        val actions = mutableListOf<String>()
        compose.setContent { FrameLESSTheme {
            PortalFollowedPublishersScreen(publishers, onBack = {}, onToggle = { publisher, _ -> actions += publisher.code })
        } }
        compose.onNodeWithTag("publisher-filter-SUBSCRIBED").performClick()
        compose.onNodeWithTag("subscription-row-donga").assertDoesNotExist()
        val mbc = compose.onNodeWithTag("subscription-row-mbc").fetchSemanticsNode().boundsInRoot.top
        val yna = compose.onNodeWithTag("subscription-row-yna").fetchSemanticsNode().boundsInRoot.top
        check(mbc < yna)
        compose.onNodeWithTag("publisher-management-query").performTextReplacement(" 연 ")
        compose.onNodeWithTag("subscription-row-mbc").assertDoesNotExist()
        compose.onNodeWithTag("subscription-button-yna").performClick()
        assertEquals(listOf("yna"), actions)
        compose.onNodeWithTag("publisher-management-query").performTextReplacement("동아")
        compose.onNodeWithText("일치하는 언론사가 없어요").assertIsDisplayed()
        compose.onNodeWithTag("publisher-filter-ALL").performClick()
        compose.onNodeWithTag("subscription-row-donga").assertIsDisplayed()
    }

    @Test fun emptySubscriptionsAndConfirmedCancellationStayInPlace() {
        val rows = mutableStateOf(publishers.map { it.copy(isFollowed = false, followOrder = null) })
        val errors = mutableStateOf(emptyMap<String, String>())
        val actions = mutableListOf<String>()
        compose.setContent { FrameLESSTheme {
            PortalFollowedPublishersScreen(rows.value, onBack = {}, isGuest = true,
                onToggle = { publisher, _ -> actions += publisher.code }, errors = errors.value)
        } }
        compose.onNodeWithTag("publisher-filter-SUBSCRIBED").performClick()
        compose.onNodeWithText("아직 구독한 언론사가 없어요").assertIsDisplayed()
        assertEquals(emptyList<String>(), actions) // a guest filter never starts authentication
        compose.onNodeWithText("전체 언론사 보기").performClick()
        compose.onNodeWithTag("publisher-filter-ALL").assertIsSelected()
        compose.runOnIdle { rows.value = rows.value.map { if (it.code == "yna") it.copy(isFollowed = true, followOrder = 0) else it } }
        compose.onNodeWithTag("publisher-filter-SUBSCRIBED").performClick()
        compose.onNodeWithTag("subscription-button-yna").performClick()
        compose.runOnIdle { errors.value = mapOf("yna" to "구독을 변경하지 못했어요") }
        compose.onNodeWithTag("subscription-row-yna").assertIsDisplayed()
        compose.onNodeWithText("구독을 변경하지 못했어요").assertIsDisplayed()
        compose.runOnIdle { rows.value = rows.value.map { it.copy(isFollowed = false, followOrder = null) }; errors.value = emptyMap() }
        compose.onNodeWithText("아직 구독한 언론사가 없어요").assertIsDisplayed()
        compose.onNodeWithTag("publisher-filter-SUBSCRIBED").assertIsSelected()
    }
}
