package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Coordinated Emergency Sound and Vibration Manager.
 * Ensures a single, non-overlapping, high-urgency siren alarm and vibration pulse.
 */
object EmergencySoundHelper {
    private const val TAG = "EmergencySoundHelper"

    @Volatile
    private var isPlaying = false

    private var activeRingtone: Ringtone? = null
    private var activeToneGenerator: ToneGenerator? = null
    private var activeVibrator: Vibrator? = null

    /**
     * Checks if the emergency alarm is currently playing.
     */
    fun isAlarmPlaying(): Boolean = isPlaying

    /**
     * Plays emergency buzzer/tone and triggers vibration pulse.
     * Prevents duplicate audio/vibration if already playing.
     */
    @Synchronized
    fun playEmergencyAlarm(context: Context) {
        if (isPlaying) {
            Log.d(TAG, "Emergency alarm is already playing; skipping duplicate play.")
            return
        }
        isPlaying = true

        // 1. Trigger urgent vibration pattern
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            activeVibrator = vibrator

            val pattern = longArrayOf(0, 600, 250, 600, 250, 900)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, -1)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed: ${e.message}")
        }

        // 2. Play emergency alert audio
        try {
            var alarmUri: Uri? = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            if (alarmUri == null) {
                alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
            if (alarmUri == null) {
                alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            }

            if (alarmUri != null) {
                val ringtone = RingtoneManager.getRingtone(context.applicationContext, alarmUri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    ringtone?.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
                ringtone?.play()
                activeRingtone = ringtone
            }
        } catch (e: Exception) {
            Log.w(TAG, "Ringtone playback failed: ${e.message}")
        }

        // Backup tone generator for distinctive emergency buzzer
        try {
            val toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            toneGenerator.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 1800)
            activeToneGenerator = toneGenerator
        } catch (e: Exception) {
            try {
                val toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
                toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP2, 1200)
                activeToneGenerator = toneGenerator
            } catch (ex: Exception) {
                Log.w(TAG, "Tone playback failed: ${ex.message}")
            }
        }
    }

    /**
     * Stops the emergency alarm sound and vibration immediately.
     */
    @Synchronized
    fun stopEmergencyAlarm() {
        isPlaying = false

        try {
            activeRingtone?.stop()
            activeRingtone = null
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping ringtone: ${e.message}")
        }

        try {
            activeToneGenerator?.stopTone()
            activeToneGenerator?.release()
            activeToneGenerator = null
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping tone generator: ${e.message}")
        }

        try {
            activeVibrator?.cancel()
            activeVibrator = null
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping vibrator: ${e.message}")
        }
    }
}
