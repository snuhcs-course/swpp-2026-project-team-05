package com.swpp.team5.frameless.ui.components

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PackedLogosInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private fun logo(id: String, code: String, name: String, opened: MutableList<String>) =
        LogoItem(PublisherItem(code, name, null), "$name 기사 열기", "view-card-article-$id") { opened += id }

    @Test fun eachPackedLogoOpensOnlyItsOwnArticle() {
        val opened = mutableListOf<String>()
        compose.setContent {
            FrameLESSTheme {
                PackedLogos(listOf(logo("first", "yna", "연합뉴스", opened), logo("second", "mbc", "MBC", opened)),
                    spacing = 3.dp)
            }
        }
        compose.onNodeWithTag("view-card-article-first").assertContentDescriptionEquals("연합뉴스 기사 열기")
        compose.onNodeWithContentDescription("연합뉴스 기사 열기").performClick()
        assertEquals(listOf("first"), opened)
        compose.onNodeWithContentDescription("MBC 기사 열기").performClick()
        assertEquals(listOf("first", "second"), opened)
    }

    @Test fun logosPastTheLimitAreCounted() {
        compose.setContent {
            FrameLESSTheme {
                PackedLogos((1..8).map { LogoItem(PublisherItem("p$it", "언론사 $it", null)) }, max = 6)
            }
        }
        compose.onNodeWithText("+2").assertIsDisplayed()
    }
}
