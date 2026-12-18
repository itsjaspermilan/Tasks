package dev.tasks

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager

/** Composed haptics: a rising swell into a crisp click for completing, a soft tick for undoing. */
class Haptics(context: Context) {
    private val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator

    private fun supported(vararg p: Int) = vibrator.areAllPrimitivesSupported(*p)

    private fun play(build: VibrationEffect.Composition.() -> Unit, fallback: Int) {
        val effect = runCatching { VibrationEffect.startComposition().apply(build).compose() }
            .getOrElse { VibrationEffect.createPredefined(fallback) }
        vibrator.vibrate(effect)
    }

    fun complete() {
        if (!supported(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)); return
        }
        play({
            addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.5f)
            addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 20)
            addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.6f, 60)
        }, VibrationEffect.EFFECT_CLICK)
    }

    fun undo() {
        if (!supported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)); return
        }
        play({ addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.7f) }, VibrationEffect.EFFECT_TICK)
    }

    /** Everything done: a climbing run of ticks that lands on a heavy thud. */
    fun allDone() {
        if (!supported(VibrationEffect.Composition.PRIMITIVE_TICK, VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_THUD)) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)); return
        }
        play({
            for (i in 0..5) addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.3f + i * 0.12f, if (i == 0) 0 else 45)
            addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 70)
            addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1f, 40)
        }, VibrationEffect.EFFECT_HEAVY_CLICK)
    }

    fun add() {
        if (supported(VibrationEffect.Composition.PRIMITIVE_TICK)) play({ addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.8f) }, VibrationEffect.EFFECT_TICK)
    }

    fun delete() = vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
}
