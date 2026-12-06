package com.swpp.team5.frameless.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
    fun introShowsExamplesAndContinueWithoutWaiting() {
        var finished = false
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FrameLESSTheme {
                OnboardingScreen(onFinish = { finished = true }, onLogin = {})
            }
        }
        compose.onNodeWithText("같은 사건,\n다른 표현.").assertIsDisplayed()
        val first = compose.onNodeWithText("여권 내부의 반발과 이견", substring = true)
        val second = compose.onNodeWithText("반발에 편승하는 공인들", substring = true)
        val note = compose.onNodeWithText("조세일보는 여권 내부의 이견을", substring = true)
        val tops = listOf(first, second, note).map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top }
        assertTrue(tops[0] < tops[1] && tops[1] < tops[2])
        compose.onNodeWithText("로그인하러 가기").assertIsDisplayed()
        compose.onNodeWithText("뉴스 읽기 시작").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(finished) }
    }

    @Test
    fun signedInReplayCanSkipWithoutShowingLogin() {
        var finishes = 0
        compose.setContent {
            FrameLESSTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.7f)) {
                    Box(Modifier.size(width = 320.dp, height = 420.dp)) {
                        OnboardingScreen(
                            onFinish = { finishes++ },
                            onLogin = {},
                            showLogin = false
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("로그인하러 가기").assertDoesNotExist()
        compose.onNodeWithText("뉴스 읽기 시작").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("건너뛰기").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, finishes) }
    }
}
