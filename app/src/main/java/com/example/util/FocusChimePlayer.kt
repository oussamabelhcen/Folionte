package com.example.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Plays a gentle two-tone harmonic bell chime when a Focus Mode session finishes.
 * Synthesizes PCM audio directly via AudioTrack (zero permissions, zero bundled audio files),
 * with a graceful ToneGenerator fallback.
 */
object FocusChimePlayer {

    suspend fun playCompletionChime() = withContext(Dispatchers.IO) {
        val played = runCatching {
            val sampleRate = 22_050
            val durationMs = 720
            val numSamples = (sampleRate * durationMs) / 1000
            val buffer = ShortArray(numSamples)

            // Two-note calm harmonic chime: C5 (523.25 Hz) -> G5 (783.99 Hz)
            val noteSwitchSample = (sampleRate * 0.24).toInt()
            for (i in 0 until numSamples) {
                val t = i.toDouble() / sampleRate.toDouble()
                val sample = if (i < noteSwitchSample) {
                    val env = exp(-t * 6.5)
                    (sin(2.0 * PI * 523.25 * t) * 0.65 + sin(2.0 * PI * 1046.50 * t) * 0.2) * env
                } else {
                    val t2 = (i - noteSwitchSample).toDouble() / sampleRate.toDouble()
                    val env = exp(-t2 * 4.8)
                    (sin(2.0 * PI * 783.99 * t2) * 0.65 + sin(2.0 * PI * 1567.98 * t2) * 0.18) * env
                }
                buffer[i] = (sample * Short.MAX_VALUE * 0.42).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val audioFormat = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            val track = AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(buffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(buffer, 0, buffer.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 80L)
            track.stop()
            track.release()
            true
        }.getOrDefault(false)

        if (!played) {
            runCatching {
                val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65)
                toneGen.startTone(ToneGenerator.TONE_PROP_ACK, 300)
                Thread.sleep(360L)
                toneGen.release()
            }
        }
    }
}
