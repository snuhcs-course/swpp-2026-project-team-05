package com.swpp.team5.frameless.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import com.swpp.team5.frameless.data.EconomicLensUi
import com.swpp.team5.frameless.data.EconomicPositionUi
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.data.ViewCardArticleUi
import com.swpp.team5.frameless.data.ViewCardItemUi
import com.swpp.team5.frameless.data.ViewCardSideUi
import com.swpp.team5.frameless.data.ViewCardUi
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderPerspectiveCardLabelTest {
    @get:Rule val compose = createComposeRule()

    private val viewCard = ViewCardUi(
        sentence = "이 기사는 법안 처리 절차에 초점을 맞춰요.",
        others = emptyList(),
        sides = listOf(
            ViewCardSideUi("same", "같은 쪽", listOf(
                ViewCardItemUi("절차 강조", listOf(ViewCardArticleUi("a2", PublisherItem("mbc", "MBC", null))))
            ))
        )
    )
    private val lens = EconomicLensUi(
        event = "기준금리 0.25%p 인하",
        views = emptyList(),
        others = emptyList(),
        position = EconomicPositionUi("완화", "금리 인하가 대출 부담을 덜 것으로 봐요.")
    )

    private fun render(darkTheme: Boolean = false, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            FrameLESSTheme(darkTheme = darkTheme) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    content()
                }
            }
        }
    }

    private fun assertLabelBetween(heading: String, label: String, insight: String) {
        val headingBottom = compose.onNodeWithText(heading).fetchSemanticsNode().boundsInRoot.bottom
        val labelBounds = compose.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val insightTop = compose.onNodeWithText(insight).fetchSemanticsNode().boundsInRoot.top
        assertTrue("label sits under the card heading", labelBounds.top >= headingBottom - 0.5f)
        assertTrue("label stays above the card's main insight", labelBounds.bottom <= insightTop + 0.5f)
    }

    @Test fun labelTextNamesTheStoredPublisherOrNothing() {
        assertEquals("현재 읽는 기사 · 연합뉴스", currentArticleLabel("연합뉴스"))
        assertEquals("현재 읽는 기사 · MBC", currentArticleLabel("  MBC "))
        assertNull(currentArticleLabel("   "))
    }

    @Test fun viewCardShowsTheCurrentPublisherUnderItsHeadingAndKeepsItsContent() {
        render { ViewCard(viewCard, publisherName = "연합뉴스", onOpenArticle = {}) }

        assertLabelBetween("이 기사의 시각", "현재 읽는 기사 · 연합뉴스", viewCard.sentence)
        compose.onNodeWithText("같은 쪽").assertIsDisplayed()
        compose.onNodeWithText("• 절차 강조").assertIsDisplayed()
    }

    @Test fun economicLensCardShowsTheCurrentPublisherUnderItsHeadingAndKeepsItsContent() {
        render { EconomicLensCard(lens, publisherName = "한국경제") }

        assertLabelBetween("경제 관점", "현재 읽는 기사 · 한국경제", "사건")
        compose.onNodeWithText(lens.event).assertIsDisplayed()
        compose.onNodeWithText("이 기사의 시각").assertIsDisplayed()
    }

    @Test fun labelStaysVisibleInDarkThemeAndAtLargeText() {
        render(darkTheme = true, fontScale = 2f) {
            androidx.compose.foundation.layout.Column {
                ViewCard(viewCard, publisherName = "연합뉴스", onOpenArticle = {})
                EconomicLensCard(lens, publisherName = "한국경제")
            }
        }
        compose.onNodeWithText("현재 읽는 기사 · 연합뉴스").assertIsDisplayed()
        compose.onNodeWithText("현재 읽는 기사 · 한국경제").assertExists()
    }

    @Test fun blankPublisherAddsNoLabel() {
        render {
            androidx.compose.foundation.layout.Column {
                ViewCard(viewCard, publisherName = " ", onOpenArticle = {})
                EconomicLensCard(lens, publisherName = "")
            }
        }
        compose.onAllNodesWithText("현재 읽는 기사", substring = true).assertCountEquals(0)
        compose.onNodeWithText(viewCard.sentence).assertIsDisplayed()
    }
}
