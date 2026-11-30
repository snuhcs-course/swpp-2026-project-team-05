package com.swpp.team5.frameless.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.swpp.team5.frameless.ui.theme.FrameLESSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

@RunWith(AndroidJUnit4::class)
class PublisherLogoTest {
    @get:Rule val compose = createComposeRule()

    @Test fun loadedArtworkHasNoAddedFrameAndPreservesTransparency() {
        val red = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.Red.toArgb()) }
        val clear = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val image = mutableStateOf(red)
        val size = mutableStateOf(24)
        val dark = mutableStateOf(false)
        val backdrop = Color(0xFF294B41)
        compose.setContent { FrameLESSTheme(darkTheme = dark.value) {
            Box(Modifier.size(size.value.dp).background(backdrop).testTag("canvas")) {
                PublisherLogoArtwork(image.value, Modifier.size(size.value.dp))
            }
        } }
        for (isDark in listOf(false, true)) for (edge in listOf(24, 44)) {
            compose.runOnIdle { dark.value = isDark; size.value = edge; image.value = red }
            val filled = compose.onNodeWithTag("canvas").captureToImage().toPixelMap()
            assertEquals(Color.Red.toArgb(), filled[1, filled.height / 2].toArgb())
            compose.runOnIdle { image.value = clear }
            val transparent = compose.onNodeWithTag("canvas").captureToImage().toPixelMap()
            assertEquals(backdrop.toArgb(), transparent[1, transparent.height / 2].toArgb())
        }
    }

    @Test fun nonSquareArtworkKeepsItsWholeImage() {
        val backdrop = Color(0xFF294B41)
        val wide = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.Red.toArgb())
            for (y in 0 until 20) for (x in 0 until 10) {
                setPixel(x, y, Color.Blue.toArgb()); setPixel(39-x, y, Color.Green.toArgb())
            }
        }
        compose.setContent { FrameLESSTheme {
            Box(Modifier.size(40.dp).background(backdrop).testTag("canvas")) {
                PublisherLogoArtwork(wide, Modifier.size(40.dp))
            }
        } }
        val pixels = compose.onNodeWithTag("canvas").captureToImage().toPixelMap()
        assertEquals(backdrop.toArgb(), pixels[pixels.width / 2, 1].toArgb())
        assertEquals(Color.Blue.toArgb(), pixels[1, pixels.height / 2].toArgb())
        assertEquals(Color.Green.toArgb(), pixels[pixels.width-2, pixels.height / 2].toArgb())
    }
}
