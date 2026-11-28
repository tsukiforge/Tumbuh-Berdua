package com.Tumbuhbersama.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.Tumbuhbersama.config.AmbientWeather
import com.Tumbuhbersama.config.TreeStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural, zero-asset ambient sound synthesizer for Tumbuh Berdua.
 * Generates subtle rustling leaves and gentle morning bird chirps via AudioTrack.
 */
class MorningAmbientAudioEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val activeTracks = Collections.synchronizedSet(mutableSetOf<AudioTrack>())
    private val lastRustleMs = AtomicLong(0L)
    private val lastBirdMs = AtomicLong(0L)
    private val lastWeatherMs = AtomicLong(0L)

    fun playEntryAmbience(stage: TreeStage, isMorning: Boolean, weather: AmbientWeather) {
        when (weather) {
            AmbientWeather.RAINY -> playRainAmbience(durationMs = 1750, peakGain = 0.105f)
            AmbientWeather.NIGHT -> playNightAmbience(durationMs = 1550, peakGain = 0.085f)
            AmbientWeather.AUTO -> if (isMorning) playMorningGreeting(stage)
        }
    }

    fun playWeatherTransition(weather: AmbientWeather, stage: TreeStage, isMorning: Boolean) {
        when (weather) {
            AmbientWeather.RAINY -> playRainAmbience(durationMs = 1850, peakGain = 0.115f)
            AmbientWeather.NIGHT -> playNightAmbience(durationMs = 1650, peakGain = 0.09f)
            AmbientWeather.AUTO -> playTreeInteraction(stage = stage, isMorning = isMorning)
        }
    }

    fun playRainAmbience(durationMs: Int = 1800, peakGain: Float = 0.11f) {
        scope.launch {
            playRainDrizzleInternal(durationMs = durationMs, peakGain = peakGain)
        }
    }

    fun playNightAmbience(durationMs: Int = 1550, peakGain: Float = 0.085f) {
        scope.launch {
            playNightCricketsInternal(durationMs = durationMs, peakGain = peakGain)
        }
    }

    fun playMorningGreeting(stage: TreeStage) {
        scope.launch {
            playLeafRustleInternal(durationMs = 760, peakGain = 0.14f)
            delay(180L)
            playMorningBirdChirpInternal(notes = if (stage.index >= 2) 3 else 2, peakGain = 0.085f)
        }
    }

    fun playTreeInteraction(
        stage: TreeStage,
        isMorning: Boolean,
        weather: AmbientWeather = AmbientWeather.AUTO,
    ) {
        when (weather) {
            AmbientWeather.RAINY -> {
                scope.launch {
                    playLeafRustleInternal(durationMs = 540, peakGain = 0.09f)
                    delay(100L)
                    playRainDrizzleInternal(durationMs = 1450, peakGain = 0.105f)
                }
            }
            AmbientWeather.NIGHT -> {
                scope.launch {
                    playLeafRustleInternal(durationMs = 520, peakGain = 0.085f)
                    delay(120L)
                    playNightCricketsInternal(durationMs = 1350, peakGain = 0.08f)
                }
            }
            AmbientWeather.AUTO -> {
                scope.launch {
                    playLeafRustleInternal(
                        durationMs = if (isMorning) 680 else 520,
                        peakGain = if (isMorning) 0.15f else 0.10f,
                    )
                    if (isMorning) {
                        delay(140L)
                        playMorningBirdChirpInternal(
                            notes = if (stage.index >= 1) 3 else 2,
                            peakGain = 0.09f,
                        )
                    }
                }
            }
        }
    }

    fun playMorningWakeCelebration(stageUpOrBonus: Boolean) {
        scope.launch {
            playLeafRustleInternal(durationMs = 820, peakGain = 0.15f)
            delay(110L)
            playMorningBirdChirpInternal(notes = 3, peakGain = 0.10f)
            if (stageUpOrBonus) {
                delay(240L)
                playSoftBreezeChimeInternal(peakGain = 0.095f)
            }
        }
    }

    fun playSingleBirdPreview() {
        scope.launch {
            playMorningBirdChirpInternal(notes = 2, peakGain = 0.09f)
        }
    }

    fun releaseAll() {
        val snapshot = synchronized(activeTracks) { activeTracks.toList() }
        snapshot.forEach { track ->
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                }
                track.release()
            }
        }
        activeTracks.clear()
    }

    private fun playLeafRustleInternal(durationMs: Int, peakGain: Float) {
        val now = System.currentTimeMillis()
        val prev = lastRustleMs.get()
        if (now - prev < RUSTLE_COOLDOWN_MS || !lastRustleMs.compareAndSet(prev, now)) return

        val sampleCount = (SAMPLE_RATE * durationMs) / 1000
        val buffer = ShortArray(sampleCount)
        val rng = Random(now)

        // Two-stage smoothed pink/bandpassed breeze noise with double swell envelope
        var lp1 = 0f
        var lp2 = 0f
        var hpPrevIn = 0f
        var hpPrevOut = 0f

        for (i in 0 until sampleCount) {
            val t = i.toFloat() / SAMPLE_RATE
            val progress = i.toFloat() / sampleCount.coerceAtLeast(1)

            // Smooth raised-cosine fade envelope + gentle flutter like leaves brushing
            val outerEnv = sin(PI * progress).toFloat().let { it * it }
            val flutter = 0.65f + 0.35f * sin(2.0 * PI * 5.2 * t + 0.4).toFloat()

            val white = rng.nextFloat() * 2f - 1f
            // Low-pass smooth for warm foliage tone (~1.6 kHz feel)
            lp1 += 0.28f * (white - lp1)
            lp2 += 0.24f * (lp1 - lp2)
            // High-pass gentle cut to remove sub-rumble
            val hpOut = 0.88f * (hpPrevOut + lp2 - hpPrevIn)
            hpPrevIn = lp2
            hpPrevOut = hpOut

            val sample = (hpOut * outerEnv * flutter * peakGain * Short.MAX_VALUE * 2.2f)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[i] = sample.toShort()
        }

        playPcmBuffer(buffer)
    }

    private fun playMorningBirdChirpInternal(notes: Int, peakGain: Float) {
        val now = System.currentTimeMillis()
        val prev = lastBirdMs.get()
        if (now - prev < BIRD_COOLDOWN_MS || !lastBirdMs.compareAndSet(prev, now)) return

        val rng = Random(now xor 0x5A17L)
        val totalMs = 240 + notes * 220
        val sampleCount = (SAMPLE_RATE * totalMs) / 1000
        val buffer = FloatArray(sampleCount)

        var cursorSample = (SAMPLE_RATE * 0.04f).toInt()
        for (noteIdx in 0 until notes) {
            val noteDurSec = 0.085f + rng.nextFloat() * 0.045f
            val noteSamples = (SAMPLE_RATE * noteDurSec).toInt()
            val baseFreq = when (noteIdx % 3) {
                0 -> 2380f + rng.nextFloat() * 240f
                1 -> 2850f + rng.nextFloat() * 260f
                else -> 2620f + rng.nextFloat() * 320f
            }
            val endFreq = if (noteIdx % 2 == 0) baseFreq * 1.24f else baseFreq * 0.86f
            var phase = 0.0
            var phase2 = 0.0

            for (j in 0 until noteSamples) {
                val targetIdx = cursorSample + j
                if (targetIdx >= sampleCount) break
                val p = j.toFloat() / noteSamples.coerceAtLeast(1)
                val t = j.toFloat() / SAMPLE_RATE

                // Smooth bell envelope (no sharp clicks)
                val env = sin(PI * p).toFloat().let { s -> s * s }
                // Gentle frequency glide + delicate vibrato
                val vibrato = 1f + 0.015f * sin(2.0 * PI * 36.0 * t).toFloat()
                val freq = (baseFreq + (endFreq - baseFreq) * sin(p * PI * 0.5).toFloat()) * vibrato

                phase += 2.0 * PI * freq / SAMPLE_RATE
                phase2 += 2.0 * PI * (freq * 2.0) / SAMPLE_RATE

                val wave = (sin(phase) * 0.85 + sin(phase2) * 0.15).toFloat()
                buffer[targetIdx] += wave * env * peakGain
            }

            val gapSec = 0.065f + rng.nextFloat() * 0.06f
            cursorSample += noteSamples + (SAMPLE_RATE * gapSec).toInt()
        }

        val pcm = ShortArray(sampleCount) { i ->
            (buffer[i] * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        playPcmBuffer(pcm)
    }

    private fun playSoftBreezeChimeInternal(peakGain: Float) {
        val chimeNotes = floatArrayOf(587.33f, 783.99f, 987.77f) // D5, G5, B5 warm triad
        val durationMs = 1050
        val sampleCount = (SAMPLE_RATE * durationMs) / 1000
        val buffer = FloatArray(sampleCount)

        chimeNotes.forEachIndexed { idx, freq ->
            val startOffset = (SAMPLE_RATE * idx * 0.12f).toInt()
            for (i in startOffset until sampleCount) {
                val t = (i - startOffset).toFloat() / SAMPLE_RATE
                val attack = (t / 0.018f).coerceIn(0f, 1f)
                val decay = exp(-3.4f * t)
                val tone = sin(2.0 * PI * freq * t).toFloat() * 0.82f +
                    sin(2.0 * PI * (freq * 2.0) * t).toFloat() * 0.18f
                buffer[i] += tone * attack * decay * peakGain
            }
        }

        val pcm = ShortArray(sampleCount) { i ->
            (buffer[i] * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        playPcmBuffer(pcm)
    }

    private fun playRainDrizzleInternal(durationMs: Int, peakGain: Float) {
        val now = System.currentTimeMillis()
        val prev = lastWeatherMs.get()
        if (now - prev < WEATHER_COOLDOWN_MS || !lastWeatherMs.compareAndSet(prev, now)) return

        val sampleCount = (SAMPLE_RATE * durationMs) / 1000
        val buffer = FloatArray(sampleCount)
        val rng = Random(now xor 0x3A19L)

        // Warm filtered steady rain wash
        var lp1 = 0f
        var lp2 = 0f
        var hpPrevIn = 0f
        var hpPrevOut = 0f
        for (i in 0 until sampleCount) {
            val progress = i.toFloat() / sampleCount.coerceAtLeast(1)
            val env = sin(PI * progress).toFloat().let { it * it }
            val white = rng.nextFloat() * 2f - 1f
            lp1 += 0.34f * (white - lp1)
            lp2 += 0.30f * (lp1 - lp2)
            val hpOut = 0.90f * (hpPrevOut + lp2 - hpPrevIn)
            hpPrevIn = lp2
            hpPrevOut = hpOut
            buffer[i] = hpOut * env * peakGain * 1.9f
        }

        // Subtle delicate raindrop plinks on leaves
        val dropCount = (durationMs / 180).coerceIn(4, 12)
        repeat(dropCount) {
            val startIdx = (sampleCount * (0.10f + rng.nextFloat() * 0.78f)).toInt()
            val dropSamples = (SAMPLE_RATE * 0.055f).toInt()
            val baseFreq = 920f + rng.nextFloat() * 760f
            var phase = 0.0
            for (j in 0 until dropSamples) {
                val idx = startIdx + j
                if (idx >= sampleCount) break
                val t = j.toFloat() / SAMPLE_RATE
                val freq = baseFreq * (1f + 0.38f * t * 14f)
                phase += 2.0 * PI * freq / SAMPLE_RATE
                val decay = exp(-58f * t)
                val attack = (t / 0.003f).coerceIn(0f, 1f)
                buffer[idx] += sin(phase).toFloat() * attack * decay * (peakGain * 0.42f)
            }
        }

        val pcm = ShortArray(sampleCount) { i ->
            (buffer[i] * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        playPcmBuffer(pcm)
    }

    private fun playNightCricketsInternal(durationMs: Int, peakGain: Float) {
        val now = System.currentTimeMillis()
        val prev = lastWeatherMs.get()
        if (now - prev < WEATHER_COOLDOWN_MS || !lastWeatherMs.compareAndSet(prev, now)) return

        val sampleCount = (SAMPLE_RATE * durationMs) / 1000
        val buffer = FloatArray(sampleCount)
        val rng = Random(now xor 0x7E21L)

        // Ultra-soft night air bed
        var lp = 0f
        for (i in 0 until sampleCount) {
            val progress = i.toFloat() / sampleCount.coerceAtLeast(1)
            val env = sin(PI * progress).toFloat()
            val white = rng.nextFloat() * 2f - 1f
            lp += 0.14f * (white - lp)
            buffer[i] = lp * env * peakGain * 0.48f
        }

        // Gentle distant cricket trills (2 soft bursts)
        val bursts = listOf(0.16f, 0.56f)
        bursts.forEachIndexed { burstIdx, startFrac ->
            val burstStart = (sampleCount * startFrac).toInt()
            val chirpCount = 3
            val pulseDur = (SAMPLE_RATE * 0.042f).toInt()
            val pulseGap = (SAMPLE_RATE * 0.028f).toInt()
            val baseFreq = if (burstIdx % 2 == 0) 3920f else 4180f

            for (c in 0 until chirpCount) {
                val cStart = burstStart + c * (pulseDur + pulseGap)
                for (j in 0 until pulseDur) {
                    val idx = cStart + j
                    if (idx >= sampleCount) break
                    val p = j.toFloat() / pulseDur.coerceAtLeast(1)
                    val t = j.toFloat() / SAMPLE_RATE
                    val env = sin(PI * p).toFloat().let { it * it }
                    val carrier = sin(2.0 * PI * baseFreq * t).toFloat()
                    val am = 0.55f + 0.45f * sin(2.0 * PI * 42.0 * t).toFloat()
                    buffer[idx] += carrier * am * env * (peakGain * 0.45f)
                }
            }
        }

        val pcm = ShortArray(sampleCount) { i ->
            (buffer[i] * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        playPcmBuffer(pcm)
    }

    private fun playPcmBuffer(pcm: ShortArray) {
        if (pcm.isEmpty()) return
        try {
            val minBufferBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(pcm.size * 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(maxOf(minBufferBytes, pcm.size * 2))
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                return
            }

            activeTracks.add(track)
            track.write(pcm, 0, pcm.size)
            track.play()

            val durationMs = (pcm.size * 1000L) / SAMPLE_RATE + 140L
            scope.launch {
                delay(durationMs)
                activeTracks.remove(track)
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.stop()
                    }
                    track.release()
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to play subtle ambient audio: ${t.message}")
        }
    }

    private companion object {
        const val TAG = "MorningAudio"
        const val SAMPLE_RATE = 22050
        const val RUSTLE_COOLDOWN_MS = 600L
        const val BIRD_COOLDOWN_MS = 1800L
        const val WEATHER_COOLDOWN_MS = 900L
    }
}
