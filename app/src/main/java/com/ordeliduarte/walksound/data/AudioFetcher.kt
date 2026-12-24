package com.ordeliduarte.walksound.data

import android.content.Context
import android.util.Log
import com.ordeliduarte.walksound.R
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Baixa o áudio de uma música em pedaços pequenos (como o YouTube espera) para um arquivo
 * temporário, e o player toca esse arquivo. Isso evita os cortes e o silêncio que acontecem
 * quando o player tenta ler o link do YouTube diretamente.
 *
 * O cache é limpo automaticamente (guarda no máximo ~300 MB, apagando os mais antigos).
 */
object AudioFetcher {

    private const val TAG = "WalkSound"
    private const val CHUNK = 1_048_576L
    private const val MAX_CACHE_BYTES = 300L * 1024 * 1024

    private const val UA_FIREFOX = WalkDownloader.USER_AGENT
    private const val UA_ANDROID = "com.google.android.youtube/19.44.38 (Linux; U; Android 14; pt_BR) gzip"
    private const val UA_IOS = "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val locks = ConcurrentHashMap<String, Any>()

    private class Attempt(val userAgent: String, val rangeAsParam: Boolean)
    private class Chunk(val code: Int, val bytes: ByteArray)

    /** Devolve o arquivo de áudio da música, baixando se ainda não estiver no cache. */
    fun get(context: Context, videoUrl: String): File {
        ErrorText.init(context)
        try {
            return getInternal(context, videoUrl)
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e.message ?: ErrorText.get(R.string.err_audio_fetch, "Couldn’t get the audio"), e)
        }
    }

    private fun getInternal(context: Context, videoUrl: String): File {
        // Música baixada: toca direto do aparelho, sem internet
        LocalStore.get(context).getDownload(videoUrl)?.let { d ->
            if (d.isDone) {
                val local = File(d.file)
                if (local.exists() && local.length() > 0) {
                    measureLoudness(context, videoUrl, local)
                    return local
                }
            }
        }

        val dir = File(context.cacheDir, "audio")
        dir.mkdirs()
        val key = keyOf(videoUrl)
        val file = File(dir, "$key.audio")

        synchronized(locks.getOrPut(key) { Any() }) {
            if (file.exists() && file.length() > 0) {
                file.setLastModified(System.currentTimeMillis())
                measureLoudness(context, videoUrl, file)
                return file
            }
            val streamUrl = YouTubeSource.audioUrl(videoUrl)
            val part = File(dir, "$key.part")
            try {
                download(streamUrl, part)
                if (!part.renameTo(file)) throw IOException(ErrorText.get(R.string.err_save_audio, "Couldn’t save the audio"))
            } catch (e: Exception) {
                part.delete()
                throw e
            }
            trim(dir)
            measureLoudness(context, videoUrl, file)
            return file
        }
    }

    /** Mede o volume da música para a normalização (se estiver ligada). Falhas são ignoradas. */
    private fun measureLoudness(context: Context, videoUrl: String, file: File) {
        try {
            PlaybackPrefs.init(context)
            if (PlaybackPrefs.normalize) Loudness.ensure(context, videoUrl, file)
        } catch (e: Exception) {
            // sem normalização para esta música
        }
    }

    /** Nome de arquivo estável para uma música. */
    fun keyOf(videoUrl: String): String = MessageDigest.getInstance("SHA-1")
        .digest(videoUrl.toByteArray())
        .joinToString("") { "%02x".format(it) }

    /** Baixa o áudio da música para o arquivo indicado (usado pelos downloads). */
    fun downloadTo(videoUrl: String, target: File) {
        try {
            val streamUrl = YouTubeSource.audioUrl(videoUrl)
            val part = File(target.path + ".part")
            try {
                download(streamUrl, part)
                if (!part.renameTo(target)) throw IOException(ErrorText.get(R.string.err_save_audio, "Couldn’t save the audio"))
            } catch (e: Exception) {
                part.delete()
                throw e
            }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e.message ?: ErrorText.get(R.string.err_audio_download, "Couldn’t download the audio"), e)
        }
    }

    private fun download(streamUrl: String, target: File) {
        val total = Regex("[?&]clen=(\\d+)").find(streamUrl)?.groupValues?.get(1)?.toLongOrNull()
        if (total == null || total <= 0) {
            downloadWhole(streamUrl, target)
            return
        }

        // Descobre qual combinação (identificação + forma de pedir o pedaço) o YouTube aceita
        var working: Attempt? = null
        var first: Chunk? = null
        var lastCode = -1
        for (attempt in attempts(streamUrl)) {
            try {
                val chunk = fetch(streamUrl, 0, minOf(CHUNK, total) - 1, attempt)
                lastCode = chunk.code
                if (chunk.code in 200..206 && chunk.bytes.isNotEmpty()) {
                    working = attempt
                    first = chunk
                    break
                }
            } catch (e: IOException) {
                Log.w(TAG, "Tentativa de download falhou: ${e.message}")
            }
        }
        val use = working ?: throw IOException(ErrorText.get(R.string.err_youtube_refused, "YouTube refused the audio download (HTTP %1\$s)", lastCode))
        val firstChunk = first ?: throw IOException(ErrorText.get(R.string.err_youtube_empty, "Empty response from YouTube"))
        Log.d(TAG, "Download com UA=${use.userAgent.take(20)} rangeParam=${use.rangeAsParam}")

        FileOutputStream(target).use { out ->
            out.write(firstChunk.bytes)
            var pos = firstChunk.bytes.size.toLong()
            while (pos < total) {
                val end = minOf(pos + CHUNK, total) - 1
                val chunk = fetch(streamUrl, pos, end, use)
                if (chunk.code !in 200..206 || chunk.bytes.isEmpty()) {
                    throw IOException(ErrorText.get(R.string.err_download_midway, "The download failed midway (HTTP %1\$s)", chunk.code))
                }
                out.write(chunk.bytes)
                pos += chunk.bytes.size
            }
        }
    }

    /** Plano B: o link não informa o tamanho, então baixa tudo em um pedido só. */
    private fun downloadWhole(streamUrl: String, target: File) {
        val request = Request.Builder()
            .url(streamUrl)
            .header("User-Agent", UA_FIREFOX)
            .header("Range", "bytes=0-")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException(ErrorText.get(R.string.err_youtube_refused, "YouTube refused the audio download (HTTP %1\$s)", response.code))
            }
            val body = response.body ?: throw IOException(ErrorText.get(R.string.err_youtube_empty, "Empty response from YouTube"))
            FileOutputStream(target).use { out -> body.byteStream().copyTo(out) }
        }
        if (target.length() == 0L) throw IOException(ErrorText.get(R.string.err_audio_empty, "The audio is empty"))
    }

    private fun fetch(streamUrl: String, start: Long, end: Long, attempt: Attempt): Chunk {
        val url = if (attempt.rangeAsParam) "$streamUrl&range=$start-$end" else streamUrl
        val builder = Request.Builder().url(url).header("User-Agent", attempt.userAgent)
        if (!attempt.rangeAsParam) builder.header("Range", "bytes=$start-$end")
        client.newCall(builder.build()).execute().use { response ->
            val bytes = if (response.isSuccessful) response.body?.bytes() ?: ByteArray(0) else ByteArray(0)
            return Chunk(response.code, bytes)
        }
    }

    private fun attempts(url: String): List<Attempt> {
        val agents = when {
            "c=ANDROID" in url -> listOf(UA_ANDROID, UA_FIREFOX, UA_IOS)
            "c=IOS" in url -> listOf(UA_IOS, UA_FIREFOX, UA_ANDROID)
            else -> listOf(UA_FIREFOX, UA_ANDROID, UA_IOS)
        }
        return agents.flatMap { ua -> listOf(Attempt(ua, true), Attempt(ua, false)) }
    }

    private fun trim(dir: File) {
        val files = dir.listFiles()
            ?.filter { it.name.endsWith(".audio") }
            ?.sortedBy { it.lastModified() }
            ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= MAX_CACHE_BYTES) break
            total -= f.length()
            f.delete()
        }
    }
}
