package com.swpp.team5.frameless

import android.app.Application
import com.swpp.team5.frameless.data.SharedPrefsAppearanceStore
import com.swpp.team5.frameless.data.syncPlatformAppearance

class FrameLESSApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        com.swpp.team5.frameless.data.initializeKakao(this)
        syncPlatformAppearance(this, SharedPrefsAppearanceStore(this).mode)
    }
}
