package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.swpp.team5.frameless.ui.screens.*
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h1000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeUtilityCardsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun appearanceAndWeatherArtworkKeepValuesAndSourceActionsIntact() {
        val dark = mutableStateOf(false)
        val condition = mutableStateOf<WeatherCondition?>(WeatherCondition.CLEAR)
        var opened: String? = null
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides object : UriHandler {
                override fun openUri(uri: String) { opened = uri }
            }) {
                FrameLESSTheme(darkTheme = dark.value) {
                    Row {
                        WeatherBriefingCard(condition.value?.let {
                            WeatherBriefing("서울", "4°", it, "14° / 4°", live = true)
                        } ?: WeatherBriefing())
                        MarketBriefingCard(MarketBriefing("NASDAQ", "24,129.50", 2.31,
                            sourceUrl = "https://m.stock.naver.com/worldstock/index/.IXIC",
                            observedAt = "2026-11-27T14:15:59-05:00", closed = true))
                    }
                }
            }
        }
        for (mode in listOf(false, true)) {
            compose.runOnIdle { dark.value = mode }
            for (weather in WeatherCondition.entries) {
                compose.runOnIdle { condition.value = weather }
                compose.onNodeWithText(weather.label, useUnmergedTree = true).assertIsDisplayed()
                compose.onNodeWithText("4°", useUnmergedTree = true).assertIsDisplayed()
                compose.onNodeWithText("24,129.50", useUnmergedTree = true).assertIsDisplayed()
                compose.onNodeWithText("+2.31%", useUnmergedTree = true).assertIsDisplayed()
            }
        }
        compose.onNodeWithTag("weather-briefing").performClick()
        compose.onNodeWithText("날씨 정보").assertIsDisplayed()
        compose.onNodeWithText("Open-Meteo").performClick()
        assertEquals("https://open-meteo.com/", opened)
        compose.onNodeWithText("CC BY 4.0").performClick()
        assertEquals("https://creativecommons.org/licenses/by/4.0/", opened)
        compose.onNodeWithText("닫기").performClick()
        compose.onNodeWithTag("market-briefing-NASDAQ").performClick()
        assertEquals("https://m.stock.naver.com/worldstock/index/.IXIC", opened)
        compose.runOnIdle { condition.value = null }
        compose.onNodeWithTag("weather-briefing").assertHasNoClickAction()
    }
}
