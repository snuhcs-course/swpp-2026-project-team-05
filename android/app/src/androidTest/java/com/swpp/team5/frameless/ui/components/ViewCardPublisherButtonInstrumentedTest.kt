package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.data.ViewCardArticleUi
import com.swpp.team5.frameless.ui.theme.Fl
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ViewCardPublisherButtonInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val first = ViewCardArticleUi("first", PublisherItem("yna", "연합뉴스", null))
    private val second = ViewCardArticleUi("second", PublisherItem("mbc", "MBC", null))
    private val third = ViewCardArticleUi("third", PublisherItem("sbs", "SBS", null))

    @Test fun pressFeedbackIsVisibleAndCancelledPressDoesNotNavigate() {
        val dark = mutableStateOf(false)
        val opened = mutableListOf<String>()
        compose.setContent {
            FrameLESSTheme(darkTheme = dark.value) {
                Box(Modifier.background(Fl.Card).padding(16.dp)) {
                    ViewCardPublisherButtons(listOf(first)) { opened += it }
                }
            }
        }
        for (darkTheme in listOf(false, true)) {
            compose.runOnIdle { dark.value = darkTheme }
            val button = compose.onNodeWithTag("view-card-article-first")
                .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
                .assertContentDescriptionEquals("연합뉴스 기사 열기")
            compose.onNodeWithTag("publisher-logo-yna", useUnmergedTree = true)
                .assertWidthIsEqualTo(24.dp).assertHeightIsEqualTo(24.dp)
            compose.onNodeWithTag("view-card-outlet-arrow", useUnmergedTree = true)
                .assertIsDisplayed().assertWidthIsEqualTo(11.dp)
            compose.onNodeWithTag("view-card-outlet-surface", useUnmergedTree = true)
                .assertWidthIsEqualTo(36.dp).assertHeightIsEqualTo(30.dp)

            val idle = button.captureToImage().toPixelMap()
            val x = idle.width * 4 / 5
            val y = idle.height / 2
            assertNotEquals(idle[0, y], idle[x, y])

            compose.mainClock.autoAdvance = false
            try {
                button.performTouchInput { down(center) }
                compose.mainClock.advanceTimeBy(100)
                assertNotEquals(idle[x, y], button.captureToImage().toPixelMap()[x, y])
                assertTrue(opened.isEmpty())
                button.performTouchInput { cancel() }
                compose.mainClock.advanceTimeBy(500)
            } finally {
                compose.mainClock.autoAdvance = true
            }
            compose.waitUntil(timeoutMillis = 2_000) {
                button.captureToImage().toPixelMap()[x, y] == idle[x, y]
            }
            assertTrue(opened.isEmpty())
        }
    }

    @Test fun releasingEachLogoOpensOnlyItsOwnArticle() {
        val opened = mutableListOf<String>()
        compose.setContent {
            FrameLESSTheme {
                ViewCardPublisherButtons(listOf(first, second)) { opened += it }
            }
        }
        compose.onNodeWithContentDescription("연합뉴스 기사 열기").performTouchInput {
            click(Offset(1f, center.y))
        }
        assertEquals(listOf("first"), opened)
        compose.onNodeWithContentDescription("MBC 기사 열기").performTouchInput { click(center) }
        assertEquals(listOf("first", "second"), opened)
    }

    @Test fun narrowRowsWrapWithoutDroppingOutlets() {
        compose.setContent {
            FrameLESSTheme {
                Box(Modifier.width(50.dp)) {
                    ViewCardPublisherButtons(listOf(first, second, third), onOpenArticle = {})
                }
            }
        }
        val buttons = listOf("first", "second", "third").map { id ->
            compose.onNodeWithTag("view-card-article-$id").assertIsDisplayed()
                .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
                .getUnclippedBoundsInRoot()
        }
        assertTrue(buttons.zipWithNext().all { (before, after) -> before.bottom <= after.top })
    }
}
