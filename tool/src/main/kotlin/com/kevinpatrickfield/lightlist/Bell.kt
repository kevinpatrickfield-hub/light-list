package com.kevinpatrickfield.lightlist

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** The beep at the end of 5 minutes, made in code: two short, soft pips. */
object Bell {
    private const val RATE = 44100
    private const val SECONDS = 0.9
    private val PIPS = listOf(0.0, 0.32)
    private const val PIP = 0.22

    private val samples: ShortArray by lazy {
        val n = (RATE * SECONDS).toInt()
        ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            var v = 0.0
            for (p in PIPS) {
                val u = t - p
                if (u in 0.0..PIP) {
                    val env = minOf(1.0, u / 0.008) * exp(-7.0 * u) * minOf(1.0, (PIP - u) / 0.02)
                    v += env * (0.8 * sin(2 * PI * 880.0 * u) + 0.15 * sin(2 * PI * 1760.0 * u))
                }
            }
            (v * 0.6 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    fun ring() {
        try {
            val data = samples
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(data.size * 2)
                .build()
            track.write(data, 0, data.size)
            track.setNotificationMarkerPosition(data.size - 1)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack) { t.release() }
                override fun onPeriodicNotification(t: AudioTrack) {}
            })
            track.play()
        } catch (e: Exception) {
            // no sound is fine: the vibration still marks the end
        }
    }
}
