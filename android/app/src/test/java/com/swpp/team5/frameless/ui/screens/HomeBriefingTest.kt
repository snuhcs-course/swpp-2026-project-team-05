package com.swpp.team5.frameless.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import com.swpp.team5.frameless.data.MarketQuote
import com.swpp.team5.frameless.data.WeatherSnapshot
import org.junit.Test

class HomeBriefingTest {
    @Test fun actualQuotesKeepTheirInstrumentAndUnavailableCardsDoNotUseDemoNumbers() {
        val quote = MarketQuote("NASDAQ", 12345.6, -0.75, "2026-11-27T13:00:00-05:00", true)
        val cards = marketBriefings(listOf(quote))
        assertEquals(listOf("KOSPI", "원·달러", "NASDAQ", "S&P 500"), cards.map { it.label })
        assertEquals("12,345.60", cards[2].value)
        assertEquals(quote.observedAt, cards[2].observedAt)
        assertTrue(cards[2].closed)
        assertEquals(listOf("—", "—", "—"), cards.filter { it.label != "NASDAQ" }.map { it.value })
        val weather = WeatherSnapshot("서울", -0.1, -6.8, 5.2, "SNOW", "2026-11-30T00:00:00+09:00").briefing()
        assertEquals("0°", weather.temperature)
        assertEquals("5° / -7°", weather.highLow)
        assertTrue(weather.live)
    }
    @Test
    fun marketDirectionFollowsNumericChangeIncludingZero() {
        assertEquals(MarketDirection.UP, marketDirection(0.32))
        assertEquals(MarketDirection.DOWN, marketDirection(-0.60))
        assertEquals(MarketDirection.FLAT, marketDirection(0.0))
        assertEquals(MarketDirection.FLAT, marketDirection(-0.0))
    }

    @Test
    fun changeLabelPreservesSignAndNormalizesNegativeZero() {
        assertEquals("+0.32%", marketChangeLabel(0.32))
        assertEquals("-0.60%", marketChangeLabel(-0.6))
        assertEquals("0.00%", marketChangeLabel(-0.0))
    }
}
