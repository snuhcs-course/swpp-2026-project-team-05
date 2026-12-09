package com.swpp.team5.frameless.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasAnyAncestor
import com.swpp.team5.frameless.ui.screens.WeatherBriefing
import com.swpp.team5.frameless.ui.screens.WeatherBriefingCard
import com.swpp.team5.frameless.ui.screens.WeatherCondition
import com.swpp.team5.frameless.ui.screens.highAndLow
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WeatherDetailTest {
    @get:Rule val compose = createComposeRule()

    @Test fun highAndLowComeFromTheTileValuesOrStayUnknown() {
        assertEquals("14°" to "4°", WeatherBriefing(highLow = "14° / 4°").highAndLow())
        assertEquals("—" to "—", WeatherBriefing().highAndLow())
        assertEquals("—" to "—", WeatherBriefing(highLow = "").highAndLow())
    }

    @Test fun tappingTheTileShowsTheReceivedValuesLargerWithTheirSource() {
        compose.setContent {
            FrameLESSTheme {
                WeatherBriefingCard(WeatherBriefing("서울", "6°", WeatherCondition.CLOUDY, "7° / 5°",
                    live = true, observedAt = "12월 9일 21:00"))
            }
        }
        compose.onNodeWithTag("weather-briefing").performClick()

        val inDetail = hasAnyAncestor(hasTestTag("weather-detail"))
        compose.onNode(hasText("6°") and inDetail).assertIsDisplayed()
        compose.onNode(hasText("흐림") and inDetail).assertIsDisplayed()
        compose.onNode(hasText("오늘 최고") and inDetail).assertIsDisplayed()
        compose.onNode(hasText("7°") and inDetail).assertIsDisplayed()
        compose.onNode(hasText("오늘 최저") and inDetail).assertIsDisplayed()
        compose.onNode(hasText("5°") and inDetail).assertIsDisplayed()
        compose.onNode(hasText("12월 9일 21:00 관측") and inDetail).assertIsDisplayed()
        compose.onNodeWithText("Open-Meteo").assertIsDisplayed()
        compose.onNodeWithText("닫기").performClick()
        compose.onNodeWithTag("weather-detail").assertDoesNotExist()
    }
}
