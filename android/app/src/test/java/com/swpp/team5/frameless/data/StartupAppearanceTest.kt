package com.swpp.team5.frameless.data

import android.app.UiModeManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.swpp.team5.frameless.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StartupAppearanceTest {
    @Test fun splashArtworkStaysCompactAndCenteredInsideSystemIconBounds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val density = context.resources.displayMetrics.density
        val side = (288 * density).toInt()
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val drawable = context.resources.getDrawable(R.drawable.ic_splash_mark, context.theme)
        drawable.setBounds(0, 0, side, side)
        drawable.draw(Canvas(bitmap))
        var left = side; var right = -1; var top = side; var bottom = -1
        for (y in 0 until side) for (x in 0 until side) {
            if ((bitmap.getPixel(x, y) ushr 24) != 0) {
                left = minOf(left, x); right = maxOf(right, x)
                top = minOf(top, y); bottom = maxOf(bottom, y)
            }
        }
        assertTrue("The shared F badge must be visible", right >= left && bottom >= top)
        assertTrue((right - left + 1) / density in 32f..56f)
        assertTrue((bottom - top + 1) / density in 32f..56f)
        assertEquals(side / 2f, (left + right + 1) / 2f, density)
        assertEquals(side / 2f, (top + bottom + 1) / 2f, density)
        bitmap.recycle()
    }

    @Test fun explicitPreferencesReachTheNativeLaunchWindowAndSystemReleasesTheOverride() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(UiModeManager::class.java)
        val store = SharedPrefsAppearanceStore(context)
        store.mode = AppearanceMode.DARK
        assertEquals(UiModeManager.MODE_NIGHT_YES, shadowOf(manager).applicationNightMode)
        assertEquals(AppearanceMode.DARK, SharedPrefsAppearanceStore(context).mode)
        store.mode = AppearanceMode.LIGHT
        assertEquals(UiModeManager.MODE_NIGHT_NO, shadowOf(manager).applicationNightMode)
        store.mode = AppearanceMode.SYSTEM
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, shadowOf(manager).applicationNightMode)
    }

    @Test
    fun olderLaunchResourcesHonorTheSavedModeWithoutChangingSystemResources() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val original = context.resources.configuration.uiMode
        val dark = startupContext(context, AppearanceMode.DARK, sdkInt = 30)
        val light = startupContext(context, AppearanceMode.LIGHT, sdkInt = 30)
        assertEquals(Configuration.UI_MODE_NIGHT_YES, dark.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
        assertEquals(0xFF202124.toInt(), dark.getColor(R.color.startup_background))
        assertEquals(0xFFFFFFFF.toInt(), light.getColor(R.color.startup_background))
        assertEquals(original, context.resources.configuration.uiMode)
        assertSame(context, startupContext(context, AppearanceMode.SYSTEM, sdkInt = 30))
    }
}
