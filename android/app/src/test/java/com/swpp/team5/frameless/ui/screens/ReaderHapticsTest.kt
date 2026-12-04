package com.swpp.team5.frameless.ui.screens

import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReaderHapticsTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val motor get() = context.getSystemService(Vibrator::class.java)
    private val fallbacks = mutableListOf<Int>()
    private fun view() = object : View(context) {
        override fun performHapticFeedback(feedbackConstant: Int): Boolean {
            fallbacks += feedbackConstant
            return true
        }
    }

    @Before fun prepare() {
        Settings.System.putInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1)
        shadowOf(motor).setHasVibrator(true)
        shadowOf(motor).setSupportedPrimitives(listOf(VibrationEffect.Composition.PRIMITIVE_CLICK))
    }

    @Test fun nativeClickUsesModeratedScaleWithoutBypassingTouchSettings() {
        ReaderHaptics(view(), motor).perform()
        val primitives = shadowOf(motor).primitiveSegmentsInPrimitiveEffects
        assertEquals(1, primitives.size)
        assertEquals(VibrationEffect.Composition.PRIMITIVE_CLICK, primitives.single().id)
        assertEquals(0.70f, primitives.single().scale, 0.001f)
        assertEquals(0, primitives.single().delay)
        val attributes = shadowOf(motor).vibrationAttributesFromLastVibration as VibrationAttributes
        assertEquals(VibrationAttributes.USAGE_TOUCH, attributes.usage)
        assertEquals(0, attributes.flags)
        assertTrue(fallbacks.isEmpty())
    }

    @Test fun disabledSystemTouchFeedbackEmitsNothing() {
        Settings.System.putInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 0)
        ReaderHaptics(view(), motor).perform()
        assertFalse(shadowOf(motor).isVibrating)
        assertTrue(fallbacks.isEmpty())
    }

    @Test fun unsupportedNativeClickFallsBackOnceToTheSystemClick() {
        shadowOf(motor).setSupportedPrimitives(emptyList())
        ReaderHaptics(view(), motor).perform()
        assertEquals(listOf(HapticFeedbackConstants.VIRTUAL_KEY), fallbacks)
        assertFalse(shadowOf(motor).isVibrating)
    }
}
