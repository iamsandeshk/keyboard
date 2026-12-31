package com.sandesh.glowkeys.ime

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.sandesh.glowkeys.render.KeyCode

/** Key vibration and sound at the user's chosen strengths (0 to 100). */
class Feedback(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
    else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)

    fun press(haptics: Int, sound: Int, code: KeyCode?) {
        if (haptics > 0 && vibrator.hasVibrator()) {
            // Motors without strength control get a longer or shorter tick instead.
            val effect = if (vibrator.hasAmplitudeControl()) VibrationEffect.createOneShot(12, (haptics * 255 / 100).coerceIn(1, 255))
            else VibrationEffect.createOneShot(4L + haptics / 5, VibrationEffect.DEFAULT_AMPLITUDE)
            vibrator.vibrate(effect)
        }
        if (sound > 0) audio.playSoundEffect(
            when (code) {
                KeyCode.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                KeyCode.ENTER -> AudioManager.FX_KEYPRESS_RETURN
                KeyCode.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                else -> AudioManager.FX_KEYPRESS_STANDARD
            },
            sound / 100f,
        )
    }
}
