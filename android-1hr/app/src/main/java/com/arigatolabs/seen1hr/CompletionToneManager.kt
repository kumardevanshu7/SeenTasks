package com.arigatolabs.seen1hr

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RawRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.arigatolabs.seen1hr.data.TimerSettingsStore

data class CuratedTuneOption(
    val id: String,
    val title: String,
    val subtitle: String,
    @param:RawRes val rawResId: Int,
)

object CompletionToneManager {
    val curatedTunes: List<CuratedTuneOption> = listOf(
        CuratedTuneOption("morning_surge", "Morning Surge", "Bright uplifting wake arpeggio", R.raw.alarm_morning_surge),
        CuratedTuneOption("studio_beacon", "Studio Beacon", "Crisp modern dual-pulse bell", R.raw.alarm_studio_beacon),
        CuratedTuneOption("zen_bowl", "Zen Bowl", "432 Hz singing bowl chime", R.raw.chime_zen_bowl),
        CuratedTuneOption("warm_marimba", "Warm Marimba", "Uplifting wood triad", R.raw.chime_warm_marimba),
        CuratedTuneOption("crystal_chord", "Crystal Calm", "Airy shimmer chord", R.raw.chime_crystal_chord),
        CuratedTuneOption("soft_bell", "Focus Bell", "Crisp dual studio bell", R.raw.chime_soft_bell),
        CuratedTuneOption("sunrise_harp", "Sunrise Harp", "Gentle ascending harp", R.raw.chime_sunrise_harp),
    )

    private var activePlayer: MediaPlayer? = null
    private var activeRingtone: Ringtone? = null

    var isLoopingRinging by mutableStateOf(false)
        private set

    fun stopAll() {
        isLoopingRinging = false
        try {
            activePlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            activePlayer?.release()
        } catch (_: Exception) {
        }
        activePlayer = null

        try {
            activeRingtone?.stop()
        } catch (_: Exception) {
        }
        activeRingtone = null
    }

    fun playSavedCompletion(context: Context) {
        val state = TimerSettingsStore(context).load()
        playTone(
            context = context,
            toneId = state.selectedToneId,
            customUri = state.customToneUri,
            isPreview = false,
            volume = 1f,
        )
        if (state.vibrateEnabled) {
            vibrateCompletion(context)
        }
    }

    fun playAlarmLoop(
        context: Context,
        toneId: String,
        customUri: String?,
        initialVolume: Float = 1f,
        vibrate: Boolean = true,
    ) {
        playTone(
            context = context,
            toneId = toneId,
            customUri = customUri,
            isPreview = false,
            volume = initialVolume.coerceIn(0.05f, 1f),
        )
        if (vibrate) {
            vibrateAlarmPattern(context)
        }
    }

    fun setActiveVolume(volume: Float) {
        val v = volume.coerceIn(0.05f, 1f)
        try {
            activePlayer?.setVolume(v, v)
        } catch (_: Exception) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                activeRingtone?.volume = v
            } catch (_: Exception) {
            }
        }
    }

    fun previewTone(context: Context, toneId: String, customUri: String? = null) {
        playTone(
            context = context,
            toneId = toneId,
            customUri = customUri,
            isPreview = true,
            volume = 1f,
        )
    }

    private fun playTone(
        context: Context,
        toneId: String,
        customUri: String?,
        isPreview: Boolean,
        volume: Float = 1f,
    ) {
        stopAll()
        if (toneId == "silent") return

        if (toneId == "device_custom" && !customUri.isNullOrBlank()) {
            playUriTone(context, Uri.parse(customUri), isPreview, volume)
            return
        }

        val match = curatedTunes.firstOrNull { it.id == toneId } ?: curatedTunes.first()
        try {
            val afd = context.resources.openRawResourceFd(match.rawResId) ?: return
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (isPreview) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.isLooping = !isPreview
            mp.setVolume(volume, volume)
            if (isPreview) {
                mp.setOnCompletionListener { player ->
                    try {
                        player.release()
                    } catch (_: Exception) {
                    }
                    if (activePlayer == player) activePlayer = null
                }
            }
            mp.prepare()
            mp.start()
            activePlayer = mp
            isLoopingRinging = !isPreview
        } catch (_: Exception) {
            val fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (fallbackUri != null) playUriTone(context, fallbackUri, isPreview, volume)
        }
    }

    private fun playUriTone(context: Context, uri: Uri, isPreview: Boolean, volume: Float = 1f) {
        // Prefer MediaPlayer for universal looping across Android versions
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(if (isPreview) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = !isPreview
                setVolume(volume, volume)
                if (isPreview) {
                    setOnCompletionListener { player ->
                        try {
                            player.release()
                        } catch (_: Exception) {
                        }
                        if (activePlayer == player) activePlayer = null
                    }
                }
                prepare()
                start()
            }
            activePlayer = mp
            isLoopingRinging = !isPreview
            return
        } catch (_: Exception) {
        }

        try {
            val rt = RingtoneManager.getRingtone(context, uri) ?: return
            rt.audioAttributes = AudioAttributes.Builder()
                .setUsage(if (isPreview) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                rt.isLooping = !isPreview
                rt.volume = volume
            }
            rt.play()
            activeRingtone = rt
            isLoopingRinging = !isPreview
        } catch (_: Exception) {
        }
    }

    fun vibrateAlarmPattern(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0L, 420L, 280L, 420L, 800L), 0)
            )
        } catch (_: Exception) {
        }
    }

    fun stopVibration(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.cancel()
        } catch (_: Exception) {
        }
    }

    fun vibrateCompletion(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0L, 260L, 140L, 340L), -1)
            )
        } catch (_: Exception) {
        }
    }
}
