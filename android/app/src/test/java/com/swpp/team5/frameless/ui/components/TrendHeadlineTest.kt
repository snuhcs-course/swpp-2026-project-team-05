package com.swpp.team5.frameless.ui.components

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.screens.TrendHeadline
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TrendHeadlineTest {
    @get:Rule val compose = createComposeRule()

    @Test fun updatedHeadlineKeepsItsOwnArticleTargetDuringAndAfterTheTransition() {
        fun item(id: String, title: String): TrendItem {
            val publisher = PublisherItem("yna", "연합뉴스", null)
            val article = ArticleSummary(id, publisher, title, NewsCategory.POLITICS,
                "2026-11-30T00:00:00Z", StoredAnalysisState.READY)
            return TrendItem("POPULAR", 2, 3, "UP",
                StorySummary("story-$id", article, 1, listOf(publisher), article.publishedAt))
        }
        val old = item("old", "기존 소식")
        val next = item("next", "갱신된 소식")
        val state = mutableStateOf(old)
        var opened: String? = null
        compose.mainClock.autoAdvance = false
        compose.setContent { FrameLESSTheme { TrendHeadline(state.value, 2) { opened = it } } }
        compose.onNodeWithText(old.story.representativeArticle.title).assertIsDisplayed()
        compose.runOnIdle { state.value = next }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("실시간 트렌드 2번, 갱신된 소식").performClick()
        assertEquals("next", opened)
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("기존 소식").assertDoesNotExist()
        compose.onNodeWithText("갱신된 소식").assertIsDisplayed().performClick()
        assertEquals("next", opened)
    }
}
