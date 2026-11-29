package com.swpp.team5.frameless.data

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build

/** API 31 persists this app-local qualifier for the OS-owned cold-start window. */
internal fun syncPlatformAppearance(context: Context, mode: AppearanceMode) {
    if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(when (mode) {
            AppearanceMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            AppearanceMode.DARK -> UiModeManager.MODE_NIGHT_YES
            AppearanceMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO // clears the app-local qualifier
        })
    }
}

internal fun startupContext(context: Context, mode: AppearanceMode, sdkInt: Int = Build.VERSION.SDK_INT): Context {
    if (sdkInt >= 31 || mode == AppearanceMode.SYSTEM) return context
    val config = Configuration(context.resources.configuration)
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        if (mode == AppearanceMode.DARK) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    return context.createConfigurationContext(config)
}
