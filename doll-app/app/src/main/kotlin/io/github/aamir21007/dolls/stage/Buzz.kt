package io.github.aamir21007.dolls.stage

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

/** Small, crisp taps in the hand. */
object Buzz {
    fun go(c: Context, strength: Float) {
        val v = c.getSystemService(Vibrator::class.java) ?: return; if (!v.hasVibrator()) return
        runCatching {
            v.vibrate(when {
                Build.VERSION.SDK_INT >= 29 -> VibrationEffect.createPredefined(if (strength < 0.42f) VibrationEffect.EFFECT_TICK else if (strength < 0.8f) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_HEAVY_CLICK)
                v.hasAmplitudeControl() -> VibrationEffect.createOneShot((8 + 14 * strength).toLong(), (40 + 160 * strength).toInt().coerceIn(1, 255))
                else -> VibrationEffect.createOneShot((6 + 10 * strength).toLong(), VibrationEffect.DEFAULT_AMPLITUDE)
            })
        }
    }
}
