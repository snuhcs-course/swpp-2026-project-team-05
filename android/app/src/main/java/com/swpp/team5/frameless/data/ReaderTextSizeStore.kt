package com.swpp.team5.frameless.data

import android.content.Context
import kotlin.math.roundToInt

/** Bounded prose sizing; Android's independent system font scale is preserved. */
internal enum class ReaderTextSize(val label: String, val bodySp: Int) {
    SMALL("작게", 14), DEFAULT("기본", 15), LARGE("크게", 18);
    fun scaled(base: Int): Int = (base * bodySp / 15f).roundToInt()
}

internal interface ReaderTextSizeStore {
    var size: ReaderTextSize
}

internal class SharedPrefsReaderTextSizeStore(context: Context) : ReaderTextSizeStore {
    private val preferences = context.applicationContext.getSharedPreferences("frameless_reading", Context.MODE_PRIVATE)
    override var size: ReaderTextSize
        get() = ReaderTextSize.entries.firstOrNull { it.name == runCatching { preferences.getString("text_size", null) }.getOrNull() }
            ?: ReaderTextSize.DEFAULT
        set(value) { preferences.edit().putString("text_size", value.name).apply() }
}
