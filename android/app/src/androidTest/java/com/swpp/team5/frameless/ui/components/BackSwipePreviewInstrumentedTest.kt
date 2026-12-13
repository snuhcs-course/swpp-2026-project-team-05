package com.swpp.team5.frameless.ui.components

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BackSwipePreviewInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val preview = BackSwipePreview()
    private val backCalls = mutableIntStateOf(0)

    private fun start() {
        compose.setContent {
            Box(Modifier.fillMaxSize().testTag("back-swipe-test")) {
                Box(Modifier.fillMaxSize()
                    .drawWithContent { if (preview.isVisible || backCalls.intValue != 0) drawContent() }
                    .background(Color.Blue))
                if (backCalls.intValue == 0) {
                    Box(Modifier.fillMaxSize()
                        .edgeSwipeBack(preview = preview) { backCalls.intValue++ }
                        .background(Color.Red))
                }
            }
        }
    }

    private fun assertColors(left: Color, right: Color) {
        val pixels = compose.onNodeWithTag("back-swipe-test").captureToImage().toPixelMap()
        assertEquals(left, pixels[pixels.width / 8, pixels.height / 2])
        assertEquals(right, pixels[pixels.width * 7 / 8, pixels.height / 2])
    }

    @Test fun platformSwipePreviewsBeforeBackAndCanBeCancelled() {
        start()
        assertColors(Color.Red, Color.Red)
        val dispatcher = compose.activity.onBackPressedDispatcher
        fun beginSwipe() {
            compose.runOnUiThread {
                dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_RIGHT))
                dispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, 0.45f, BackEventCompat.EDGE_RIGHT))
            }
            assertColors(Color.Red, Color.Blue)
            compose.runOnIdle { assertEquals(0, backCalls.intValue) }
        }

        beginSwipe()
        compose.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        assertColors(Color.Red, Color.Red)
        compose.runOnIdle { assertEquals(0, backCalls.intValue) }

        beginSwipe()
        compose.runOnUiThread { dispatcher.onBackPressed() }
        assertColors(Color.Blue, Color.Blue)
        compose.runOnIdle { assertEquals(1, backCalls.intValue) }
    }

    @Test fun appEdgeSwipeRevealsPreviousContentBeforePopping() {
        start()
        val surface = compose.onNodeWithTag("back-swipe-test")
        surface.performTouchInput {
            down(Offset(2f, center.y))
            moveTo(Offset(width * 0.45f, center.y), delayMillis = 180)
        }
        assertColors(Color.Blue, Color.Red)
        compose.runOnIdle { assertEquals(0, backCalls.intValue) }
        surface.performTouchInput { up() }
        assertColors(Color.Blue, Color.Blue)
        compose.runOnIdle { assertEquals(1, backCalls.intValue) }
    }
}
