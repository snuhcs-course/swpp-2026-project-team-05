package com.swpp.team5.frameless.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h820dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnboardingScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun comparisonHoldsThenMovesUpWithItsNoteBeforeActionsAppear() {
        var finished = false
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FrameLESSTheme {
                OnboardingScreen(onFinish = { finished = true }, onLogin = {})
            }
        }
        val first = compose.onNodeWithText("조세일보 · 정치")
        val second = compose.onNodeWithText("경기일보 · 정치")
        val comparison = compose.onNodeWithText("비교 포인트: 조세일보는 여권 내부의 이견을", substring = true)
        val explanation = compose.onNodeWithText("FrameLESS는 같은 사건을", substring = true)
        val start = compose.onNodeWithText("시작하기")

        compose.mainClock.advanceTimeBy(850)
        first.assertIsDisplayed()
        second.assertIsNotDisplayed()
        start.assertIsNotDisplayed()

        compose.mainClock.advanceTimeBy(1250)
        second.assertIsDisplayed()
        comparison.assertIsNotDisplayed()

        compose.mainClock.advanceTimeBy(750)
        first.assertIsDisplayed()
        comparison.assertIsDisplayed()
        second.assertIsDisplayed()
        val firstTop = first.fetchSemanticsNode().boundsInRoot.top
        val comparisonTop = comparison.fetchSemanticsNode().boundsInRoot.top
        val secondTop = second.fetchSemanticsNode().boundsInRoot.top
        assertTrue(firstTop < comparisonTop && comparisonTop < secondTop)

        compose.mainClock.advanceTimeBy(950)
        first.assertIsDisplayed()
        second.assertIsDisplayed()
        comparison.assertIsDisplayed()
        explanation.assertIsNotDisplayed()
        assertEquals(firstTop, first.fetchSemanticsNode().boundsInRoot.top, 1f)
        assertEquals(comparisonTop, comparison.fetchSemanticsNode().boundsInRoot.top, 1f)
        assertEquals(secondTop, second.fetchSemanticsNode().boundsInRoot.top, 1f)

        compose.mainClock.advanceTimeBy(1400)
        val firstShift = firstTop - first.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        val comparisonShift = comparisonTop - comparison.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        val secondShift = secondTop - second.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        assertTrue(firstShift > 0f)
        assertEquals(firstShift, comparisonShift, 1f)
        assertEquals(firstShift, secondShift, 1f)
        explanation.assertIsDisplayed()
        start.assertIsNotDisplayed()

        compose.mainClock.advanceTimeBy(2150)
        compose.onNodeWithText("판단은 여러분의 몫이에요.").assertIsDisplayed()
        compose.onNodeWithText("로그인하러 가기").assertIsDisplayed()
        val arrow = compose.onNodeWithTag("onboarding-start-arrow", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(arrow.fetchSemanticsNode().boundsInRoot.left >
            compose.onNodeWithText("시작하기", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.right)
        start.assertIsDisplayed().performClick()
        assertTrue(finished)
    }
}
