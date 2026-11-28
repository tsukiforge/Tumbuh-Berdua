package com.Tumbuhbersama.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import com.Tumbuhbersama.R
import com.Tumbuhbersama.config.AmbientWeather

/**
 * Loops the bundled ambient OGG tracks while the room screen is open.
 *
 * [MorningAmbientAudioEngine] only fires short synthesized cues, so the raw
 * `amb_*.ogg` assets were never heard before. This player picks the track that
 * matches the selected weather theme and loops it at a low volume until the
 * user leaves the room or turns the ambient sound switch off.
 */
class RoomAmbiencePlayer(context: Context) {

    private val appContext: Context = context.applicationContext
    private var player: MediaPlayer? = null
    private var loadedResId: Int = 0
    private var shouldPlay: Boolean = false

    fun play(weather: AmbientWeather, isMorning: Boolean) {
        shouldPlay = true
        val resId = resourceFor(weather, isMorning)
        val current = player
        if (current != null && loadedResId == resId) {
            runCatching {
                if (!current.isPlaying) current.start()
            }
            return
        }

        releasePlayer()
        val created = runCatching {
            MediaPlayer.create(
                appContext,
                resId,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
                AudioManager.AUDIO_SESSION_ID_GENERATE,
            )
        }.getOrNull()

        if (created == null) {
            Log.w(TAG, "Unable to create media player for ambience track $resId")
            return
        }

        loadedResId = resId
        player = created
        runCatching {
            created.isLooping = true
            created.setVolume(VOLUME, VOLUME)
            created.start()
        }.onFailure { error ->
            Log.w(TAG, "Unable to start ambience loop: ${error.message}")
            releasePlayer()
        }
    }

    /** Keeps the loop silent while the app is in the background. */
    fun pause() {
        runCatching {
            val current = player ?: return
            if (current.isPlaying) current.pause()
        }
    }

    /** Resumes only when the room still wants ambience. */
    fun resume() {
        if (!shouldPlay) return
        runCatching {
            val current = player ?: return
            if (!current.isPlaying) current.start()
        }
    }

    fun stop() {
        shouldPlay = false
        releasePlayer()
    }

    fun release() {
        shouldPlay = false
        releasePlayer()
    }

    private fun releasePlayer() {
        val current = player
        player = null
        loadedResId = 0
        if (current == null) return
        runCatching { current.stop() }
        runCatching { current.release() }
    }

    private fun resourceFor(weather: AmbientWeather, isMorning: Boolean): Int = when (weather) {
        AmbientWeather.RAINY -> R.raw.amb_rain_soft
        AmbientWeather.NIGHT -> R.raw.amb_night_crickets
        AmbientWeather.AUTO -> if (isMorning) R.raw.amb_morning_birds else R.raw.amb_day_breeze
    }

    private companion object {
        const val TAG = "RoomAmbience"
        const val VOLUME = 0.32f
    }
}
