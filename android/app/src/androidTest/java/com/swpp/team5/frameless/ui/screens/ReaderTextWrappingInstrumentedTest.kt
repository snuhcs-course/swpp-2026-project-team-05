package com.swpp.team5.frameless.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.data.TextRange
import com.swpp.team5.frameless.ui.theme.NewsLineBreak
import com.swpp.team5.frameless.ui.theme.NewsTextLocales
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Runs against native/OEM line breaking; host ICU alone misses Korean word grouping. */
class ReaderTextWrappingInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun koreanSyllableWrappingPreservesSourceAndFindingGeometry() {
        val source = "가나다라마 바사아자차카 타파하가나"
        compose.setContent {
            val measurer = rememberTextMeasurer()
            for (family in listOf(FontFamily.Serif, FontFamily.SansSerif)) {
                for (size in listOf(16, 24)) {
                    val style = TextStyle(fontFamily = family, fontSize = size.sp,
                        lineBreak = NewsLineBreak, localeList = NewsTextLocales)
                    val width = measurer.measure("가나다라마 바사", style).size.width + 1
                    val layout = measurer.measure(source, style, constraints = Constraints(maxWidth = width))
                    assertEquals(source, layout.layoutInput.text.text)
                    assertTrue("Wrap inside the second Korean word", layout.getLineEnd(0, true) in 7..11)
                    val marker = TextRange(6, 12)
                    val fragments = ReaderTextGeometry(0, source.length, layout, Offset.Zero).fragments(marker)
                    assertTrue("The finding spans both real lines", fragments.size >= 2)
                    fragments.forEach { fragment ->
                        assertTrue(layout.getOffsetForPosition(fragment.bounds.center) in marker.start until marker.end)
                    }
                }
            }
        }
        compose.waitForIdle()
    }
}
