package com.swpp.team5.frameless.data

import android.app.UiModeManager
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StartupAppearanceTest {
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
