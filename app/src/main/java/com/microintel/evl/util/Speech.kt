package com.microintel.evl.util

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import com.microintel.evl.data.Dictionary
import com.microintel.evl.data.Store
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Plays the recorded human pronunciation from the dictionary when it is already cached on the device
 * (instant), otherwise the device voice (Android text-to-speech) right away while the recording
 * downloads in the background for next time.
 *
 * Every call to speak()/stop() bumps [gen]; any audio that becomes ready after that is dropped,
 * so a word can never be pronounced late (e.g. after a session has finished).
 */
object Speech {
    val supported = true
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pending: String? = null
    private var pendingGen = 0
    private var player: MediaPlayer? = null
    private var appCtx: Context? = null
    @Volatile private var gen = 0
    private val io = Executors.newSingleThreadExecutor()
    private val downloading = HashSet<String>()

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                tts?.setSpeechRate(1.05f)
                ttsReady = true
                pending?.let { if (pendingGen == gen) say(it, pendingGen); pending = null }
            }
        }
    }

    private fun say(text: String, my: Int) {
        if (my != gen) return
        if (!ttsReady) { pending = text; pendingGen = my; return }
        try { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "evl") } catch (_: Exception) { /* ignore */ }
    }

    private fun cacheFile(url: String): File? {
        val c = appCtx ?: return null
        val dir = File(c.cacheDir, "audio").apply { mkdirs() }
        return File(dir, url.hashCode().toUInt().toString(16) + "_" + url.length + ".mp3")
    }

    /** Download a recording into the cache (background, once). */
    private fun download(url: String) {
        val f = cacheFile(url) ?: return
        if (f.exists() && f.length() > 0) return
        synchronized(downloading) { if (!downloading.add(url)) return }
        io.execute {
            try {
                val tmp = File(f.path + ".tmp")
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 5000; conn.readTimeout = 8000
                conn.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                if (tmp.length() > 0) tmp.renameTo(f) else tmp.delete()
            } catch (_: Exception) { /* will use the device voice */ }
            finally { synchronized(downloading) { downloading.remove(url) } }
        }
    }

    /** Warm the cache for a word so its first pronunciation is instant. */
    fun preload(text: String) {
        val url = Dictionary.audioUrl(text)
        if (url.isNotEmpty()) download(url)
    }

    fun speak(text: String, force: Boolean = false) {
        if (!force && !Store.settings.speech) return
        stop()
        val my = gen
        val url = Dictionary.audioUrl(text)
        if (url.isEmpty()) { Dictionary.warmAudio(text); say(text, my); return }
        val f = cacheFile(url)
        if (f != null && f.exists() && f.length() > 0) {
            try {
                val mp = MediaPlayer()
                mp.setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).setUsage(AudioAttributes.USAGE_MEDIA).build())
                mp.setDataSource(f.path)
                mp.setOnPreparedListener { if (my == gen) it.start() else try { it.release() } catch (_: Exception) {} }
                mp.setOnCompletionListener { try { it.release() } catch (_: Exception) {}; if (player === it) player = null }
                mp.setOnErrorListener { p, _, _ -> try { p.release() } catch (_: Exception) {}; if (player === p) player = null; f.delete(); say(text, my); true }
                player = mp
                mp.prepareAsync()
                return
            } catch (_: Exception) { /* fall through to the device voice */ }
        }
        download(url)
        say(text, my)
    }

    fun stop() {
        gen++
        pending = null
        player?.let { try { it.stop() } catch (_: Exception) {}; try { it.release() } catch (_: Exception) {} }
        player = null
        try { tts?.stop() } catch (_: Exception) { /* ignore */ }
    }

    /** Vibrate once (single value) or as a pattern: on, off, on, … in milliseconds. */
    fun vibrate(ctx: Context, vararg pattern: Long) {
        try {
            @Suppress("DEPRECATION")
            val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= 26) {
                if (pattern.size == 1) v.vibrate(VibrationEffect.createOneShot(pattern[0], VibrationEffect.DEFAULT_AMPLITUDE))
                else v.vibrate(VibrationEffect.createWaveform(longArrayOf(0L) + pattern, -1))
            }
        } catch (_: Exception) { /* unsupported */ }
    }
}
