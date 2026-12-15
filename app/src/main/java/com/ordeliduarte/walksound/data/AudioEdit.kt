package com.ordeliduarte.walksound.data

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Edição de áudio: corta, aplica fade, volume, normalização e velocidade.
 * O som é decodificado para um arquivo temporário (PCM de 16 bits), editado e depois
 * gravado em AAC (.m4a) ou WAV. Usar arquivos em vez de memória evita travar em músicas longas.
 */
object AudioEdit {

    class Pcm(val file: File, val sampleRate: Int, val channels: Int, val frames: Long) {
        val durationUs: Long get() = frames * 1_000_000L / sampleRate
    }

    class Params(
        val fadeInSec: Float = 0f,
        val fadeOutSec: Float = 0f,
        val gain: Float = 1f,
        val normalize: Boolean = false,
        val speed: Float = 1f
    )

    class Peaks(val values: FloatArray, val durationUs: Long)

    // ---------------- Decodificação ----------------

    /** Lê o áudio e entrega os trechos entre [startUs] e [endUs] a [sink]. */
    private fun decode(
        path: String,
        startUs: Long,
        endUs: Long,
        sink: (data: ByteBuffer, firstFrame: Long, sampleRate: Int, channels: Int) -> Unit
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(path)
            var index = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
                if (mime != null && mime.startsWith("audio/")) {
                    index = i
                    break
                }
            }
            if (index < 0) throw IOException("Arquivo sem áudio")
            extractor.selectTrack(index)
            val format = extractor.getTrackFormat(index)
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            if (startUs > 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val input = codec.dequeueInputBuffer(10_000)
                    if (input >= 0) {
                        val buffer = codec.getInputBuffer(input)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val output = codec.dequeueOutputBuffer(info, 10_000)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val out = codec.outputFormat
                    sampleRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (output >= 0) {
                    val buffer = codec.getOutputBuffer(output)!!
                    if (info.size > 0) {
                        val frameBytes = 2 * channels
                        val frames = info.size / frameBytes
                        val bufferStart = info.presentationTimeUs
                        val bufferEnd = bufferStart + frames * 1_000_000L / sampleRate
                        if (bufferEnd > startUs) {
                            val from = if (startUs > bufferStart) ((startUs - bufferStart) * sampleRate / 1_000_000L).toInt() else 0
                            val to = if (endUs < bufferEnd) min(frames, ((endUs - bufferStart) * sampleRate / 1_000_000L).toInt()) else frames
                            if (to > from) {
                                buffer.limit(info.offset + to * frameBytes)
                                buffer.position(info.offset + from * frameBytes)
                                sink(buffer, bufferStart * sampleRate / 1_000_000L + from, sampleRate, channels)
                            }
                        }
                        if (bufferEnd >= endUs) outputDone = true
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    codec.releaseOutputBuffer(output, false)
                }
            }
        } finally {
            try {
                codec?.stop()
            } catch (e: Exception) {
                // já parado
            }
            codec?.release()
            extractor.release()
        }
    }

    /** Desenho da onda sonora: um valor de 0 a 1 por barra. */
    fun peaks(path: String, bars: Int = 600): Peaks {
        val blocks = ArrayList<Float>()
        var blockMax = 0
        var count = 0
        var lastFrame = 0L
        var rate = 48_000
        decode(path, 0L, Long.MAX_VALUE) { data, first, sampleRate, channels ->
            rate = sampleRate
            val shorts = data.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val frames = shorts.remaining() / channels
            for (f in 0 until frames) {
                var m = 0
                for (c in 0 until channels) m = max(m, abs(shorts.get().toInt()))
                if (m > blockMax) blockMax = m
                if (++count == 1024) {
                    blocks.add(blockMax / 32768f)
                    blockMax = 0
                    count = 0
                }
            }
            lastFrame = first + frames
        }
        if (blocks.isEmpty()) throw IOException("Áudio vazio")
        val values = FloatArray(bars) { bar ->
            val from = bar * blocks.size / bars
            val to = max(from + 1, (bar + 1) * blocks.size / bars).coerceAtMost(blocks.size)
            var peak = 0f
            for (i in from until to) peak = max(peak, blocks[i])
            peak
        }
        return Peaks(values, lastFrame * 1_000_000L / rate)
    }

    /** Decodifica só o trecho escolhido para um arquivo PCM temporário. */
    fun decodeRange(path: String, startUs: Long, endUs: Long, out: File): Pcm {
        var frames = 0L
        var rate = 0
        var channels = 0
        out.outputStream().channel.use { channel ->
            decode(path, startUs, endUs) { data, _, sampleRate, c ->
                rate = sampleRate
                channels = c
                frames += data.remaining() / (2 * c)
                while (data.hasRemaining()) channel.write(data)
            }
        }
        if (frames <= 0) throw IOException("Trecho vazio")
        return Pcm(out, rate, channels, frames)
    }

    // ---------------- Efeitos ----------------

    /** Aplica velocidade, fades, volume e normalização. */
    fun process(input: Pcm, params: Params, out: File): Pcm {
        val channels = input.channels
        val speed = params.speed.coerceIn(0.25f, 4f)
        val outFrames = max(1L, (input.frames / speed).toLong())
        val fadeIn = (params.fadeInSec * input.sampleRate).toLong()
        val fadeOut = (params.fadeOutSec * input.sampleRate).toLong()

        RandomAccessFile(input.file, "r").channel.use { source ->
            val map = source.map(FileChannel.MapMode.READ_ONLY, 0, source.size()).order(ByteOrder.LITTLE_ENDIAN)

            fun sample(frame: Long, channel: Int): Float {
                val position = frame * speed
                val i0 = position.toLong()
                val fraction = (position - i0).toFloat()
                val a = min(i0, input.frames - 1)
                val b = min(i0 + 1, input.frames - 1)
                val va = map.getShort(((a * channels + channel) * 2).toInt()).toFloat()
                val vb = map.getShort(((b * channels + channel) * 2).toInt()).toFloat()
                return va + (vb - va) * fraction
            }

            fun fade(frame: Long): Float {
                var f = 1f
                if (fadeIn > 0 && frame < fadeIn) f = frame / fadeIn.toFloat()
                if (fadeOut > 0) {
                    val remaining = outFrames - 1 - frame
                    if (remaining < fadeOut) f = min(f, remaining / fadeOut.toFloat())
                }
                return f
            }

            var gain = params.gain
            if (params.normalize) {
                var peak = 0f
                for (i in 0 until outFrames) {
                    val f = fade(i)
                    for (c in 0 until channels) peak = max(peak, abs(sample(i, c)) * f)
                }
                if (peak > 0f) gain *= min(8f, 0.98f * 32767f / peak)
            }

            out.outputStream().channel.use { target ->
                val chunk = ByteBuffer.allocate(1 shl 16).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until outFrames) {
                    val f = fade(i) * gain
                    for (c in 0 until channels) {
                        chunk.putShort((sample(i, c) * f).toInt().coerceIn(-32768, 32767).toShort())
                    }
                    if (chunk.remaining() < 2 * channels) {
                        chunk.flip()
                        while (chunk.hasRemaining()) target.write(chunk)
                        chunk.clear()
                    }
                }
                chunk.flip()
                while (chunk.hasRemaining()) target.write(chunk)
            }
        }
        return Pcm(out, input.sampleRate, channels, outFrames)
    }

    // ---------------- Gravação ----------------

    /** AAC de 192 kbps dentro de um .m4a (toca em qualquer aparelho). */
    fun encodeAac(pcm: Pcm, out: File) {
        if (pcm.channels > 2) throw IOException("Só mono ou estéreo")
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, pcm.sampleRate, pcm.channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 16)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val output = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = output
            var track = -1
            val frameBytes = 2 * pcm.channels
            val total = pcm.frames * frameBytes

            RandomAccessFile(pcm.file, "r").channel.use { source ->
                val map = source.map(FileChannel.MapMode.READ_ONLY, 0, source.size())
                var offset = 0L
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                while (!outputDone) {
                    if (!inputDone) {
                        val input = codec.dequeueInputBuffer(10_000)
                        if (input >= 0) {
                            val buffer = codec.getInputBuffer(input)!!
                            buffer.clear()
                            var n = min(buffer.remaining().toLong(), total - offset).toInt()
                            n -= n % frameBytes
                            val pts = offset / frameBytes * 1_000_000L / pcm.sampleRate
                            if (n <= 0) {
                                codec.queueInputBuffer(input, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val part = map.duplicate()
                                part.position(offset.toInt())
                                part.limit(offset.toInt() + n)
                                buffer.put(part)
                                codec.queueInputBuffer(input, 0, n, pts, 0)
                                offset += n
                            }
                        }
                    }
                    val output = codec.dequeueOutputBuffer(info, 10_000)
                    if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        track = muxer!!.addTrack(codec.outputFormat)
                        muxer!!.start()
                        muxerStarted = true
                    } else if (output >= 0) {
                        val buffer = codec.getOutputBuffer(output)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && muxerStarted) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            muxer!!.writeSampleData(track, buffer, info)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                        codec.releaseOutputBuffer(output, false)
                    }
                }
            }
        } finally {
            try {
                codec.stop()
            } catch (e: Exception) {
                // já parado
            }
            codec.release()
            try {
                if (muxerStarted) muxer?.stop()
            } catch (e: Exception) {
                // arquivo incompleto
            }
            muxer?.release()
        }
    }

    /** WAV sem perdas (arquivo grande). */
    fun encodeWav(pcm: Pcm, out: File) {
        val dataSize = pcm.frames * pcm.channels * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt((36 + dataSize).toInt()); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(pcm.channels.toShort())
            putInt(pcm.sampleRate); putInt(pcm.sampleRate * pcm.channels * 2)
            putShort((pcm.channels * 2).toShort()); putShort(16)
            put("data".toByteArray()); putInt(dataSize.toInt())
        }
        out.outputStream().use { target ->
            target.write(header.array())
            pcm.file.inputStream().use { it.copyTo(target) }
        }
    }

    // ---------------- Prévia ----------------

    /** Toca o resultado pelo alto-falante. Bloqueia até acabar; cancelar a corrotina interrompe. */
    fun play(pcm: Pcm, shouldContinue: () -> Boolean, onProgress: (Float) -> Unit) {
        val mask = if (pcm.channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val minimum = AudioTrack.getMinBufferSize(pcm.sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(pcm.sampleRate)
                    .setChannelMask(mask)
                    .build()
            )
            .setBufferSizeInBytes(max(minimum, 1 shl 16))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        try {
            RandomAccessFile(pcm.file, "r").channel.use { source ->
                val total = source.size()
                val map = source.map(FileChannel.MapMode.READ_ONLY, 0, total)
                val bytes = ByteArray(1 shl 14)
                track.play()
                var offset = 0L
                while (offset < total && shouldContinue()) {
                    val n = min(bytes.size.toLong(), total - offset).toInt()
                    val part = map.duplicate()
                    part.position(offset.toInt())
                    part.get(bytes, 0, n)
                    track.write(bytes, 0, n)
                    offset += n
                    onProgress(offset.toFloat() / total)
                }
                if (shouldContinue()) {
                    // deixa o final tocar
                    Thread.sleep(300)
                }
            }
        } finally {
            try {
                track.stop()
            } catch (e: Exception) {
                // já parado
            }
            track.release()
        }
    }
}
