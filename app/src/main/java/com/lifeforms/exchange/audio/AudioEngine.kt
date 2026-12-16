package com.lifeforms.exchange.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** Original, fully synthesised ambience (wind, water, rain, creatures) and interface sounds. No audio assets. */
class AudioEngine {
    @Volatile var enabled = true
    @Volatile var master = 0.7f
    @Volatile var ambience = 0.7f
    @Volatile var creatures = 0.6f
    @Volatile var ui = 0.6f
    @Volatile var wind = 0.2f
    @Volatile var water = 0.2f
    @Volatile var rain = 0f
    @Volatile var life = 0f
    @Volatile var night = 0f
    private val sfx = ConcurrentLinkedQueue<Int>()
    @Volatile private var running = false
    private var thread: Thread? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread { loop() }.also { it.isDaemon = true; it.start() }
    }

    fun stop() { running = false; thread = null }

    fun click(kind: Int = 0) { if (enabled) sfx.add(kind) }

    private fun loop() {
        val rate = 22050
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(max(minBuf, 4096) * 2).setTransferMode(AudioTrack.MODE_STREAM).build()
        } catch (e: Exception) { running = false; return }
        val buf = ShortArray(1024)
        var seed = 12345; var playing = false
        var windLp = 0f; var wA = 0f; var wB = 0f; var rLp = 0f
        var gust = 0.0; var babble = 0.0; var crick = 0.0
        var chirpLeft = 0; var chirpFreq = 0.0; var chirpPh = 0.0
        var blipLeft = 0; var blipFreq = 0.0; var blipPh = 0.0
        fun rnd(): Float { seed = seed * 1664525 + 1013904223; return (seed ushr 8) / 8388608f - 1f }
        while (running) {
            if (!enabled) {
                if (playing) { track.pause(); playing = false }
                try { Thread.sleep(150) } catch (e: InterruptedException) {}
                continue
            }
            if (!playing) { track.play(); playing = true }
            val wd = wind; val wt = water; val rn = rain; val lf = life; val nt = night
            for (i in buf.indices) {
                val n = rnd()
                windLp += (n - windLp) * (0.02f + 0.03f * wd)
                gust += 2 * PI * 0.15 / rate
                var s = windLp * wd * (0.6f + 0.4f * sin(gust).toFloat()) * 2.2f
                wA += (n - wA) * 0.25f; wB += (wA - wB) * 0.25f
                babble += 2 * PI * 1.7 / rate
                s += (wA - wB) * wt * (0.6f + 0.4f * sin(babble).toFloat()) * 1.4f
                rLp += (n - rLp) * 0.5f
                s += (n - rLp) * rn * 0.5f
                s *= ambience
                var c = 0f
                if (chirpLeft > 0) {
                    chirpPh += 2 * PI * chirpFreq / rate; chirpFreq += 0.6
                    val env = sin(PI * chirpLeft / 2400.0).toFloat().let { it * it }
                    c = sin(chirpPh).toFloat() * env * 0.35f; chirpLeft--
                } else if (lf > 0f && (rnd() + 1f) * 0.5f < 0.00003f * lf * (1f - 0.6f * nt)) { chirpLeft = 2400; chirpFreq = 1200.0 + (rnd() + 1f) * 900.0 }
                if (nt > 0.3f) { crick += 2 * PI * 5.0 / rate; if (sin(crick) > 0.6) c += sin(i * 0.9).toFloat() * 0.04f * nt }
                var u = 0f
                if (blipLeft > 0) {
                    blipPh += 2 * PI * blipFreq / rate
                    u = sin(blipPh).toFloat() * sin(PI * blipLeft / 2400.0).toFloat() * 0.3f; blipLeft--
                } else sfx.poll()?.let { blipLeft = 2400; blipFreq = if (it == 0) 620.0 else 880.0; blipPh = 0.0 }
                val out = (s + c * creatures + u * ui) * master
                buf[i] = (out.coerceIn(-1f, 1f) * 12000f).toInt().toShort()
            }
            track.write(buf, 0, buf.size)
        }
        try { track.stop() } catch (e: Exception) {}
        track.release()
    }
}
