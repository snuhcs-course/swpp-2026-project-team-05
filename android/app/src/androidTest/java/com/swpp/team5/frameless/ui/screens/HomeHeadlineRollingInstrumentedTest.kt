package com.swpp.team5.frameless.ui.screens

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import com.swpp.team5.frameless.ui.viewmodel.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeHeadlineRollingInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private fun story(id: String, title: String): StorySummary {
        val p = PublisherItem("yna", "연합뉴스", null)
        val a = ArticleSummary(id, p, title, NewsCategory.SOCIETY, "2026-11-30T00:00:00Z", StoredAnalysisState.READY)
        return StorySummary("story-$id", a, 1, listOf(p), a.publishedAt)
    }
    @Test fun staggersSectionsAndOnlyTrendsExpand() {
        val trends = (1..5).map { TrendItem("POPULAR", it, null, null, story("t$it", "트렌드 $it")) }
        val issues = (1..3).map { IssueHeadline(story("i$it", "이슈 $it"), (4-it).toLong()) }
        var opened: String? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FrameLESSTheme {
                PortalHomeScreen(emptyList(), emptyList(), false, null, rememberLazyListState(),
                    onSearch = {}, onArticle = { opened = it }, onProfile = {}, onSubscriptions = {}, onRetry = {},
                    trends = TrendsState(page = TrendPage("2026-11-30T00:00:00Z", false, trends)),
                    highlights = HomeHighlightsState(HomeHighlights("2026-11-30T00:00:00Z", null, issues[0], issues)))
            }
        }
        compose.onNodeWithText("트렌드 1").assertIsDisplayed()
        compose.onNodeWithText("이슈 1").assertIsDisplayed()
        val labelBounds = compose.onNodeWithText("이슈").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithContentDescription("이슈 펼치기").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(3_600); compose.waitForIdle()
        compose.onNodeWithText("트렌드 3").assertIsDisplayed()
        compose.onNodeWithText("이슈 1").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        compose.onAllNodesWithText("이슈").assertCountEquals(1)
        assertEquals(labelBounds, compose.onNodeWithText("이슈").fetchSemanticsNode().boundsInRoot)
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        compose.onNodeWithText("이슈 2").assertIsDisplayed()
        compose.onNodeWithContentDescription("실시간 트렌드 펼치기").performClick()
        compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
        compose.mainClock.advanceTimeBy(8_100); compose.waitForIdle()
        (1..5).forEach { compose.onNodeWithText("트렌드 $it").assertIsDisplayed() }
        compose.onNodeWithText("이슈 1").assertDoesNotExist()
        compose.onNodeWithText("이슈 2").assertDoesNotExist()
        compose.onNodeWithText("이슈 3").assertIsDisplayed()
        compose.onNodeWithText("트렌드 5").performClick()
        assertEquals("t5", opened)
        compose.onNodeWithText("이슈 3").performClick()
        assertEquals("i3", opened)
        compose.onNodeWithContentDescription("실시간 트렌드 접기").performClick()
        compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
        // Settle the 260ms section resize and 360ms headline transition before checking visibility.
        compose.mainClock.advanceTimeBy(700); compose.waitForIdle()
        compose.onNodeWithText("트렌드 1").assertIsDisplayed()
        compose.onNodeWithText("트렌드 5").assertDoesNotExist()
        compose.onNodeWithText("이슈 3").assertIsDisplayed()
        compose.onNodeWithContentDescription("이슈 접기").assertDoesNotExist()
    }
}
