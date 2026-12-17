package com.ordeliduarte.walksound.chat

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File

/** Gravação de mensagem de voz (AAC mono), com pausa e retomada. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var segmentStart = 0L
    private var accumulated = 0L
    var paused = false
        private set

    val active: Boolean get() = recorder != null

    /** Quanto tempo já foi gravado, sem contar as pausas. */
    fun elapsedMs(): Long = accumulated + if (paused || recorder == null) 0L else SystemClock.elapsedRealtime() - segmentStart

    fun start(): Boolean {
        val target = File(File(context.cacheDir, "voice").apply { mkdirs() }, "voz-${System.currentTimeMillis()}.m4a")
        val media = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            media.setAudioSource(MediaRecorder.AudioSource.MIC)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setAudioEncodingBitRate(64_000)
            media.setAudioSamplingRate(44_100)
            media.setAudioChannels(1)
            media.setOutputFile(target.path)
            media.prepare()
            media.start()
            recorder = media
            file = target
            accumulated = 0L
            paused = false
            segmentStart = SystemClock.elapsedRealtime()
            true
        } catch (e: Exception) {
            media.release()
            false
        }
    }

    fun pause() {
        val media = recorder ?: return
        if (paused) return
        try {
            media.pause()
            accumulated += SystemClock.elapsedRealtime() - segmentStart
            paused = true
        } catch (e: Exception) {
            // ignora
        }
    }

    fun resume() {
        val media = recorder ?: return
        if (!paused) return
        try {
            media.resume()
            segmentStart = SystemClock.elapsedRealtime()
            paused = false
        } catch (e: Exception) {
            // ignora
        }
    }

    /** Nível do som agora, de 0 a 1. */
    fun level(): Float {
        val media = recorder ?: return 0f
        if (paused) return 0f
        return try {
            Math.sqrt(media.maxAmplitude / 32767.0).toFloat().coerceIn(0f, 1f)
        } catch (e: Exception) {
            0f
        }
    }

    /** Termina e devolve o arquivo; null se ficou curto demais para gravar. */
    fun stop(): File? {
        val media = recorder ?: return null
        val result = file
        recorder = null
        file = null
        return try {
            media.stop()
            result
        } catch (e: Exception) {
            result?.delete()
            null
        } finally {
            media.release()
        }
    }

    fun cancel() {
        stop()?.delete()
    }
}
