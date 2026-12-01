package com.microintel.evl.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import com.microintel.evl.data.Store
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** Small synthesised sound effects (same notes as the web app's WebAudio sounds). Respects the Audio switch. */
object Sfx {
    private const val RATE = 22050
    private class Tone(val f: Double, val t0: Double, val dur: Double, val wave: Int = 0, val vol: Double = 0.16)   // wave: 0 sine, 1 square, 2 saw

    private fun run(freqs: List<Int>, step: Double, dur: Double) = freqs.mapIndexed { i, f -> Tone(f.toDouble(), i * step, dur) }

    private val defs: Map<String, List<Tone>> = mapOf(
        "ok" to listOf(Tone(660.0, 0.0, 0.1), Tone(880.0, 0.09, 0.16)),
        "bad" to listOf(Tone(200.0, 0.0, 0.18, 2, 0.1), Tone(140.0, 0.14, 0.22, 2, 0.1)),
        "combo" to run(listOf(523, 659, 784, 1047), 0.07, 0.14),
        "level" to run(listOf(523, 659, 784, 1047, 1319), 0.09, 0.2),
        "goal" to run(listOf(659, 784, 988, 1319), 0.1, 0.22),
        "lucky" to listOf(Tone(988.0, 0.0, 0.1), Tone(1319.0, 0.1, 0.18)),
        "star" to listOf(Tone(1175.0, 0.0, 0.12), Tone(1568.0, 0.08, 0.2)),
        "chest" to run(listOf(392, 523, 659, 784, 1047), 0.08, 0.2),
        "tick" to listOf(Tone(880.0, 0.0, 0.06, 1, 0.07)),
        "end" to listOf(Tone(784.0, 0.0, 0.14), Tone(659.0, 0.14, 0.14), Tone(523.0, 0.28, 0.3))
    )
    private val cache = HashMap<String, ShortArray>()
    private val main = Handler(Looper.getMainLooper())

    private fun render(name: String): ShortArray? = cache.getOrPut(name) {
        val tones = defs[name] ?: return null
        val total = tones.maxOf { it.t0 + it.dur } + 0.05
        val buf = DoubleArray((total * RATE).toInt() + 1)
        for (t in tones) {
            val start = (t.t0 * RATE).toInt()
            val n = (t.dur * RATE).toInt()
            for (i in 0 until n) {
                val sec = i.toDouble() / RATE
                val env = if (sec < 0.01) t.vol * (sec / 0.01) else t.vol * (0.0001 / t.vol).pow((sec - 0.01) / (t.dur - 0.01))
                val ph = (t.f * sec) % 1.0
                val w = when (t.wave) { 1 -> if (ph < 0.5) 1.0 else -1.0; 2 -> 2.0 * ph - 1.0; else -> sin(2 * PI * ph) }
                if (start + i < buf.size) buf[start + i] += w * env
            }
        }
        ShortArray(buf.size) { (buf[it].coerceIn(-1.0, 1.0) * 32000).toInt().toShort() }
    }

    fun play(name: String) {
        if (!Store.settings.speech) return
        try {
            val pcm = render(name) ?: return
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            main.postDelayed({ try { track.release() } catch (_: Exception) {} }, (pcm.size * 1000L / RATE) + 300)
        } catch (_: Exception) { /* audio unavailable */ }
    }
}
