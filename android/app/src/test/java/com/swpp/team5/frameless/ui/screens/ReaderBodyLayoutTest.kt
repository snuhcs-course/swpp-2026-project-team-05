package com.swpp.team5.frameless.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.data.TextRange
import com.swpp.team5.frameless.ui.theme.NewsLineBreak
import com.swpp.team5.frameless.ui.theme.NewsTextLocales
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class ReaderBodyLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun koreanWordsWrapBetweenSyllablesWithoutChangingSourceOrMarkerOffsets() {
        val source = "가나다라마 바사아자차카 타파하가나"
        lateinit var layout: TextLayoutResult
        compose.setContent {
            val measurer = rememberTextMeasurer()
            val style = TextStyle(fontSize = 16.sp, lineBreak = NewsLineBreak, localeList = NewsTextLocales)
            val width = measurer.measure("가나다라마 바사", style).size.width + 1
            layout = measurer.measure(source, style, constraints = Constraints(maxWidth = width))
        }
        compose.runOnIdle {
            assertEquals(source, layout.layoutInput.text.text)
            val marker = TextRange(6, 12)
            assertTrue(layout.getLineEnd(0, visibleEnd = true) in 7..11)
            val fragments = ReaderTextGeometry(0, source.length, layout, Offset.Zero).fragments(marker)
            assertTrue(fragments.size >= 2)
            fragments.forEach { fragment ->
                assertTrue(layout.getOffsetForPosition(fragment.bounds.center) in marker.start until marker.end)
            }
        }
    }

    @Test
    fun splitMarkersUseRealFragmentsAndSharedGeometryRestoresTextAfterImageReflow() {
        lateinit var original: ReaderBodyGeometry
        lateinit var collapsed: ReaderBodyGeometry
        compose.setContent {
            val measurer = rememberTextMeasurer()
            val first = measurer.measure(AnnotatedString("첫 문단이다. "), TextStyle(fontSize = 16.sp), constraints = Constraints(maxWidth = 300))
            val second = measurer.measure(AnnotatedString("두 번째 문단이다. "), TextStyle(fontSize = 16.sp), constraints = Constraints(maxWidth = 300))
            val start = first.layoutInput.text.length
            original = ReaderBodyGeometry(listOf(
                ReaderTextGeometry(0, start, first, Offset(0f, 100f)),
                ReaderTextGeometry(start, start + second.layoutInput.text.length, second, Offset(0f, 700f))
            ))
            collapsed = ReaderBodyGeometry(listOf(
                ReaderTextGeometry(0, start, first, Offset(0f, 100f)),
                ReaderTextGeometry(start, start + second.layoutInput.text.length, second, Offset(0f, 200f))
            ))
        }
        compose.runOnIdle {
            val crossBoundary = TextRange(5, 12)
            val fragments = original.fragments(crossBoundary)
            assertEquals(2, fragments.size)
            assertTrue(fragments.first().bounds.bottom < 200f)
            assertTrue(fragments.last().bounds.top >= 700f)
            assertTrue(original.nearestFragment(crossBoundary, 680f)!!.bounds.top >= 700f)
            val anchor = original.capture("hash", 690)!!
            assertEquals(190f, collapsed.restore(anchor, "hash")!!, 1f)
            assertNull(collapsed.restore(anchor, "changed-hash"))
            assertNull(original.yForOffset(-1))
            assertEquals(700f, original.yForOffset(8)!!, 0.1f)
        }
    }
}
