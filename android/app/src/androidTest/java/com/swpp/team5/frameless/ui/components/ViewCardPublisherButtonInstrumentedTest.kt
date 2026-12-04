package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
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

    @Test fun pressFeedbackIsVisibleAndCancelledPressDoesNotNavigate() {
        val dark = mutableStateOf(false)
        val opened = mutableListOf<String>()
        compose.setContent {
            FrameLESSTheme(darkTheme = dark.value) {
                Box(Modifier.background(Fl.TintSame).padding(16.dp)) {
                    ViewCardPublisherButton(first) { opened += it }
                }
            }
        }
        for (mode in listOf(false, true)) {
            compose.runOnIdle { dark.value = mode }
            val button = compose.onNodeWithTag("view-card-article-first")
                .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
                .assertContentDescriptionEquals("연합뉴스 기사 열기")
            compose.onNodeWithTag("publisher-logo-yna", useUnmergedTree = true)
                .assertWidthIsEqualTo(24.dp).assertHeightIsEqualTo(24.dp)
            val before = button.captureToImage().toPixelMap()
            val x = before.width / 8
            val y = before.height / 2
            compose.mainClock.autoAdvance = false
            button.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(100)
            assertNotEquals("Visible feedback surrounds the opaque artwork in both themes",
                before[x, y], button.captureToImage().toPixelMap()[x, y])
            assertTrue(opened.isEmpty())
            button.performTouchInput { cancel() }
            compose.mainClock.advanceTimeBy(500)
            compose.mainClock.autoAdvance = true
            compose.waitUntil(timeoutMillis = 2_000) {
                button.captureToImage().toPixelMap()[x, y] == before[x, y]
            }
            assertTrue(opened.isEmpty())
        }
    }

    @Test fun releasingEachLogoOpensOnlyItsOwnArticle() {
        val opened = mutableListOf<String>()
        compose.setContent {
            FrameLESSTheme {
                Row {
                    ViewCardPublisherButton(first) { opened += it }
                    ViewCardPublisherButton(second) { opened += it }
                }
            }
        }
        compose.onNodeWithContentDescription("연합뉴스 기사 열기").performClick()
        assertEquals(listOf("first"), opened)
        compose.onNodeWithContentDescription("MBC 기사 열기").performClick()
        assertEquals(listOf("first", "second"), opened)
    }
}
