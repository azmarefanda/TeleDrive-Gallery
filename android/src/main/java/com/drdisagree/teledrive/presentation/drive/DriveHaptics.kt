package com.drdisagree.teledrive.presentation.drive

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.core.content.ContextCompat

object DriveHaptics {

    fun tap(view: View) {
        runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        pressBounce(view)
    }

    fun pressBounce(view: View) {
        runCatching {
            view.animate().cancel()
            view.animate()
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(70L)
                .withEndAction {
                    view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(110L)
                        .start()
                }
                .start()
        }
    }

    fun select(view: View) {
        runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    fun confirmAction(context: Context) {
        vibrateOneShot(context, durationMs = 28L, amplitude = 110)
    }

    fun deleteWarning(context: Context) {
        if (!hasVibratePermission(context)) return
        val vibrator = getVibrator(context)?.takeIf { it.hasVibrator() } ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0L, 26L, 45L, 38L)
                val amplitudes = intArrayOf(0, 120, 0, 175)
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(45L)
            }
        }
    }

    private fun vibrateOneShot(context: Context, durationMs: Long, amplitude: Int) {
        if (!hasVibratePermission(context)) return
        val vibrator = getVibrator(context)?.takeIf { it.hasVibrator() } ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        }
    }

    private fun hasVibratePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.VIBRATE) ==
            PackageManager.PERMISSION_GRANTED

    private fun getVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
