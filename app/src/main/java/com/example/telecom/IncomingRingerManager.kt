package com.example.telecom

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Plays the user's real device incoming call ringtone and vibration pattern while RINGING,
 * strictly respecting Android's ringer mode (Normal / Vibrate / Silent).
 * Stops immediately on Pick up, Hang up, or Disconnect.
 * Note: Never plays any announcement during recording or ongoing calls.
 */
class IncomingRingerManager(private val context: Context) {

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var isRinging = false

    @Synchronized
    fun startRinging() {
        if (isRinging) return
        val audioManager = context.getSystemService(AudioManager::class.java)
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL

        isRinging = true

        when (ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> {
                // Respect user's Silent mode completely.
                return
            }
            AudioManager.RINGER_MODE_VIBRATE -> {
                startVibration()
            }
            else -> {
                startRingtoneAudio()
                startVibration()
            }
        }
    }

    @Synchronized
    fun stopRinging() {
        isRinging = false
        runCatching {
            ringtone?.let {
                if (it.isPlaying) it.stop()
            }
        }
        ringtone = null
        runCatching {
            vibrator?.cancel()
        }
        vibrator = null
    }

    private fun startRingtoneAudio() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return
            val player = RingtoneManager.getRingtone(context, uri) ?: return
            player.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                player.isLooping = true
            }
            player.play()
            ringtone = player
        }.onFailure {
            Log.w("IncomingRingerManager", "Unable to start ringtone: ${it.message}")
        }
    }

    @Suppress("DEPRECATION")
    private fun startVibration() {
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vib.hasVibrator()) return

            val pattern = longArrayOf(0L, 650L, 950L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                vib.vibrate(pattern, 0)
            }
            vibrator = vib
        }.onFailure {
            Log.w("IncomingRingerManager", "Unable to vibrate: ${it.message}")
        }
    }
}
