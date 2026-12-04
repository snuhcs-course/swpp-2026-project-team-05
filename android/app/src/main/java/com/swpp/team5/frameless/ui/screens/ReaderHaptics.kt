package com.swpp.team5.frameless.ui.screens

import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View

/** A short, moderated native click; device touch-feedback settings still apply. */
internal class ReaderHaptics(
    private val view: View,
    private val vibrator: Vibrator? = view.context.getSystemService(Vibrator::class.java)
) {
    private val click = if (Build.VERSION.SDK_INT >= 30 && vibrator?.hasVibrator() == true &&
        vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)) {
        VibrationEffect.startComposition()
            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.70f).compose()
    } else null
    private val legacyAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

    // Honor the legacy toggle too on devices that retain it; TOUCH attributes
    // additionally enforce the platform's current vibration policy.
    @Suppress("DEPRECATION")
    fun perform() {
        if (Settings.System.getInt(view.context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return
        val effect = click
        val motor = vibrator
        if (effect == null || motor == null) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        } else if (Build.VERSION.SDK_INT >= 33) {
            motor.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            motor.vibrate(effect, legacyAttributes)
        }
    }
}
