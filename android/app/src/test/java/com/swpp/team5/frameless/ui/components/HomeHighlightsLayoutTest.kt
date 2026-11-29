package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.screens.PortalHomeScreen
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import com.swpp.team5.frameless.ui.viewmodel.HomeHighlightsState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h1000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeHighlightsLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun absentHighlightsLeaveNoRowAndOneCandidateUsesOnlyOneCompactRow() {
        val publisher = PublisherItem("yna", "연합뉴스", null)
        val article = ArticleSummary("issue", publisher, "독자 반응이 모인 소식", NewsCategory.POLITICS,
            "2026-11-30T00:00:00Z", StoredAnalysisState.READY)
        val story = StorySummary("story", article, 1, listOf(publisher), article.publishedAt)
        val state = mutableStateOf(HomeHighlightsState())
        var opened: String? = null
        compose.setContent {
            FrameLESSTheme {
                PortalHomeScreen(emptyList(), emptyList(), false, null, rememberLazyListState(),
                    onSearch = {}, onArticle = { opened = it }, onProfile = {}, onSubscriptions = {},
                    onRetry = {}, highlights = state.value)
            }
        }
        fun headingY() = compose.onNodeWithText("주요 뉴스").getUnclippedBoundsInRoot().top.value
        val baseline = headingY()
        compose.onNodeWithTag("home-highlights").assertDoesNotExist()
        compose.runOnIdle {
            state.value = HomeHighlightsState(HomeHighlights("2026-11-30T00:00:00Z", null, IssueHeadline(story, 2)))
        }
        val one = compose.onNodeWithTag("home-highlights").getUnclippedBoundsInRoot()
        val oneHeight = (one.bottom - one.top).value
        assertTrue("One headline must stay compact, actual height: $oneHeight dp", oneHeight <= 44f)
        assertEquals(oneHeight, headingY() - baseline, 0.5f)
        compose.onNodeWithText("속보").assertDoesNotExist()
        compose.onNodeWithText(article.title).performClick()
        assertEquals(article.id, opened)
        compose.runOnIdle { state.value = state.value.copy(page = state.value.page!!.copy(
            breaking = BreakingHeadline(article.copy(id = "breaking", title = "새 속보"), "2026-11-30T01:00:00Z"))) }
        val both = compose.onNodeWithTag("home-highlights").getUnclippedBoundsInRoot()
        assertTrue((both.bottom - both.top).value > oneHeight)
        compose.runOnIdle { state.value = HomeHighlightsState() }
        compose.onNodeWithTag("home-highlights").assertDoesNotExist()
        assertEquals(baseline, headingY(), 0.5f)
    }
}
