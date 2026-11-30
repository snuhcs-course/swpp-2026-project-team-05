package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.ui.screens.IssueHeadlines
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
class HeadlineRollingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun canonicalPositionsAndTargetsSurviveWrapAndReplacement() {
        val start = mutableIntStateOf(0)
        val items = mutableStateOf(listOf("a", "b", "c", "d", "e"))
        var opened: String? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FrameLESSTheme {
                HeadlineWindow(items.value, start.intValue, 2, true) { item, position ->
                    Box(Modifier.fillMaxWidth().height(40.dp).clickable { opened = item }) { Text("$position:$item") }
                }
            }
        }
        compose.onNodeWithText("1:a").assertIsDisplayed()
        compose.runOnIdle { start.intValue = 4 }
        compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100); compose.waitForIdle()
        compose.onNodeWithText("5:e").performClick()
        assertEquals("e", opened)
        compose.onAllNodesWithText("1:a").onLast().performClick()
        assertEquals("a", opened)
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("2:b").assertDoesNotExist()
        compose.onNodeWithText("5:e").assertIsDisplayed()
        compose.runOnIdle { items.value = listOf("z"); start.intValue = 0 }
        compose.mainClock.advanceTimeByFrame(); compose.waitForIdle(); compose.mainClock.advanceTimeBy(400); compose.waitForIdle()
        compose.onNodeWithText("1:z").assertIsDisplayed().performClick()
        assertEquals("z", opened)
        compose.onNodeWithText("5:e").assertDoesNotExist()
    }

    @Test fun snapshotReplacementStartsAtTheFirstEntryWithAFullDwell() {
        val items = mutableStateOf(listOf("a", "b", "c"))
        compose.mainClock.autoAdvance = false
        compose.setContent { FrameLESSTheme {
            RotatingHeadlines(items.value, 1, true, false) { item, position ->
                Box(Modifier.height(40.dp)) { Text("$position:$item") }
            }
        } }
        compose.mainClock.advanceTimeBy(5_500); compose.waitForIdle()
        compose.onNodeWithText("2:b").assertIsDisplayed()
        compose.runOnIdle { items.value = listOf("x", "y", "z") }
        compose.mainClock.advanceTimeByFrame(); compose.waitForIdle(); compose.mainClock.advanceTimeBy(350); compose.waitForIdle()
        compose.onNodeWithText("1:x").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        compose.onNodeWithText("1:x").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle()
        compose.onNodeWithText("2:y").assertIsDisplayed()
        compose.onNodeWithText("2:b").assertDoesNotExist()
    }

    @Test fun issueLabelStaysFixedAndTouchDoesNotStealClicks() {
        var touching by mutableStateOf(false)
        var opened: String? = null
        val issues = (1..3).map { i ->
            val p = PublisherItem("yna", "연합뉴스", null)
            val a = ArticleSummary("i$i", p, "이슈 $i", NewsCategory.SOCIETY, "2026-11-30T00:00:00Z", StoredAnalysisState.READY)
            IssueHeadline(StorySummary("story-$i", a, 1, listOf(p), a.publishedAt), (4-i).toLong())
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FrameLESSTheme {
                Box(Modifier.testTag("touch-surface").trackHeadlineTouch { touching = it }) {
                    IssueHeadlines(issues, enabled = !touching, animate = true) { opened = it }
                }
            }
        }
        val labelBounds = compose.onNodeWithText("이슈").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithContentDescription("이슈 펼치기").assertDoesNotExist()
        compose.onNodeWithContentDescription("이슈 접기").assertDoesNotExist()
        compose.onNodeWithText("이슈 1").assertIsDisplayed()
        compose.onNodeWithTag("touch-surface").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(6_000); compose.waitForIdle()
        compose.onNodeWithText("이슈 1").assertIsDisplayed()
        compose.onNodeWithTag("touch-surface").performTouchInput { up() }
        assertEquals("i1", opened) // observation did not steal the original click
        compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        compose.onNodeWithText("이슈 1").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(3_600); compose.waitForIdle()
        compose.onAllNodesWithText("이슈").assertCountEquals(1)
        assertEquals(labelBounds, compose.onNodeWithText("이슈").fetchSemanticsNode().boundsInRoot)
        compose.mainClock.advanceTimeBy(400); compose.waitForIdle()
        compose.onNodeWithText("이슈 2").assertIsDisplayed()
        compose.onNodeWithText("이슈 1").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(5_000); compose.waitForIdle()
        compose.onNodeWithText("이슈 3").assertIsDisplayed().performClick()
        assertEquals("i3", opened)
        compose.onNodeWithText("이슈 2").assertDoesNotExist()
        assertEquals(labelBounds, compose.onNodeWithText("이슈").fetchSemanticsNode().boundsInRoot)
    }
}
