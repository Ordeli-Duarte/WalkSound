package com.ordeliduarte.walksound.data

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Mede o volume médio de cada música (um trecho de ~20 s do meio) e calcula quantos dB
 * subir ou descer para todas ficarem parecidas. Guarda o resultado para não medir de novo.
 */
object Loudness {

    private const val TARGET_DB = -16f
    private const val SECONDS = 20
    private const val MAX_GAIN_DB = 6f
    private const val MIN_GAIN_DB = -10f

    private lateinit var prefs: SharedPreferences
    private val gains = ConcurrentHashMap<String, Float>()

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("loudness", Context.MODE_PRIVATE)
        prefs.all.forEach { (key, value) -> if (value is Float) gains[key] = value }
    }

    /** Ajuste em dB para a música (0 se ainda não medida). */
    fun gainDb(videoUrl: String): Float = gains[AudioFetcher.keyOf(videoUrl)] ?: 0f

    /** Mede a música se ainda não foi medida. Chamar fora da thread principal. */
    fun ensure(context: Context, videoUrl: String, file: File) {
        init(context)
        val key = AudioFetcher.keyOf(videoUrl)
        if (gains.containsKey(key)) return
        val measured = measureDb(file) ?: return
        val gain = (TARGET_DB - measured).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        gains[key] = gain
        prefs.edit().putFloat(key, gain).apply()
    }

    /** Volume médio (RMS) em dBFS de um trecho da música, ou null se não conseguir decodificar. */
    private fun measureDb(file: File): Float? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                    track = i
                    format = f
                    break
                }
            }
            if (track < 0 || format == null) return null
            extractor.selectTrack(track)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            if (durationUs > 60_000_000L) {
                extractor.seekTo((durationUs * 0.3).toLong(), MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            val maxSamples = sampleRate.toLong() * channels * SECONDS

            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            val info = MediaCodec.BufferInfo()
            var sumSquares = 0.0
            var count = 0L
            var inputDone = false
            var outputDone = false
            var pcmFloat = false
            val deadline = System.nanoTime() + 5_000_000_000L

            while (!outputDone && count < maxSamples && System.nanoTime() < deadline) {
                if (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(5_000)
                    if (inIndex >= 0) {
                        val buffer = decoder.getInputBuffer(inIndex) ?: break
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = decoder.dequeueOutputBuffer(info, 5_000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val out = decoder.outputFormat
                        pcmFloat = out.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            out.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    outIndex >= 0 -> {
                        val out = decoder.getOutputBuffer(outIndex)
                        if (out != null && info.size > 0) {
                            out.position(info.offset)
                            out.limit(info.offset + info.size)
                            out.order(ByteOrder.nativeOrder())
                            if (pcmFloat) {
                                val floats = out.asFloatBuffer()
                                while (floats.hasRemaining()) {
                                    val v = floats.get().toDouble()
                                    sumSquares += v * v
                                    count++
                                }
                            } else {
                                val shorts = out.asShortBuffer()
                                while (shorts.hasRemaining()) {
                                    val v = shorts.get() / 32768.0
                                    sumSquares += v * v
                                    count++
                                }
                            }
                        }
                        decoder.releaseOutputBuffer(outIndex, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                    }
                }
            }

            if (count < 10_000L) return null
            val rms = sqrt(sumSquares / count)
            if (rms <= 0.0) return null
            return (20.0 * log10(rms)).toFloat()
        } catch (e: Exception) {
            return null
        } finally {
            try {
                codec?.stop()
            } catch (e: Exception) {
                // já parado
            }
            try {
                codec?.release()
            } catch (e: Exception) {
                // já liberado
            }
            extractor.release()
        }
    }
}
