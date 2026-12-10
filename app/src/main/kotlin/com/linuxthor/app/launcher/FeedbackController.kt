package com.linuxthor.app.launcher

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.Build
import java.io.File

/**
 * Optional soft UI click sounds, haptic feedback, and local BGM playback.
 * Silent by default unless explicitly enabled by the user in Personalization.
 */
class FeedbackController(private val context: Context) {

    private var toneGenerator: ToneGenerator? = null
    private var bgmPlayer: MediaPlayer? = null
    private var currentBgmPath: String? = null

    fun playNavigate(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (soundEnabled) playSoftClick(ToneGenerator.TONE_PROP_BEEP, 22)
        if (hapticsEnabled) vibrate(12, 55)
    }

    fun playConfirm(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (soundEnabled) playSoftClick(ToneGenerator.TONE_PROP_ACK, 36)
        if (hapticsEnabled) vibrate(22, 110)
    }

    fun updateBgm(enabled: Boolean, filePath: String?) {
        if (!enabled || filePath.isNullOrBlank() || !File(filePath).exists()) {
            stopBgm()
            return
        }
        if (currentBgmPath == filePath && bgmPlayer?.isPlaying == true) return
        stopBgm()
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(filePath)
                isLooping = true
                setVolume(0.35f, 0.35f)
                prepare()
                start()
            }
            bgmPlayer = player
            currentBgmPath = filePath
        }
    }

    fun pauseBgm() {
        runCatching {
            if (bgmPlayer?.isPlaying == true) bgmPlayer?.pause()
        }
    }

    fun resumeBgm(enabled: Boolean, filePath: String?) {
        if (!enabled) return
        if (bgmPlayer != null && currentBgmPath == filePath) {
            runCatching { bgmPlayer?.start() }
        } else {
            updateBgm(enabled, filePath)
        }
    }

    fun stopBgm() {
        runCatching {
            bgmPlayer?.stop()
            bgmPlayer?.release()
        }
        bgmPlayer = null
        currentBgmPath = null
    }

    fun release() {
        stopBgm()
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }

    private fun playSoftClick(tone: Int, durationMs: Int) {
        runCatching {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_SYSTEM, 28)
            }
            toneGenerator?.startTone(tone, durationMs)
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrate(durationMs: Long, amplitude: Int) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                mgr?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        }
    }
}
