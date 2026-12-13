package com.swpp.team5.frameless.ui.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import com.swpp.team5.frameless.data.PublisherItem
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Rule
import org.junit.Test

class PackedLogosInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun logosPastTheLimitAreCounted() {
        compose.setContent {
            FrameLESSTheme {
                PackedLogos((1..8).map { PublisherItem("p$it", "언론사 $it", null) }, max = 6)
            }
        }
        compose.onNodeWithText("+2").assertIsDisplayed()
    }
}
