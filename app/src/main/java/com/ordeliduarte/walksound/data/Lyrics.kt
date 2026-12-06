package com.ordeliduarte.walksound.data

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class LyricLine(val timeMs: Long, val text: String)

/** Letra de uma música: texto simples e/ou sincronizada (linha por linha). */
data class LyricsResult(val plain: String?, val synced: List<LyricLine>)

/**
 * Busca letras na LRCLIB (serviço aberto, gratuito e sem anúncios) e guarda no aparelho
 * como .json (cache) e .txt (texto puro), para funcionar sem internet depois.
 */
object Lyrics {

    private const val USER_AGENT = "WalkSound (https://github.com/Ordeli-Duarte/WalkSound)"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** Chamar fora da thread principal. Devolve null se não houver letra. */
    fun load(context: Context, videoUrl: String, title: String, artist: String, durationSec: Long): LyricsResult? {
        val key = AudioFetcher.keyOf(videoUrl)
        val dir = AppStorage.lyricsDir(context)
        val cache = File(dir, "$key.json")

        if (cache.exists()) {
            try {
                val o = JSONObject(cache.readText())
                val plain = if (o.isNull("plain")) null else o.optString("plain").ifEmpty { null }
                val lrc = if (o.isNull("synced")) "" else o.optString("synced", "")
                return LyricsResult(plain, parseLrc(lrc))
            } catch (e: Exception) {
                cache.delete()
            }
        }

        val cleanArtist = artist.removeSuffix(" - Topic").trim()
        val found = search(title, cleanArtist, durationSec)
            ?: search(title, "", durationSec)
            ?: return null

        val plain = found.optString("plainLyrics", "").ifEmpty { null }
        val synced = if (found.isNull("syncedLyrics")) "" else found.optString("syncedLyrics", "")
        if (plain == null && synced.isEmpty()) return null

        try {
            val saved = JSONObject().put("plain", plain ?: JSONObject.NULL).put("synced", synced)
            cache.writeText(saved.toString())
            File(dir, "$key.txt").writeText(plain ?: parseLrc(synced).joinToString("\n") { it.text })
        } catch (e: Exception) {
            // sem espaço: segue sem guardar
        }
        return LyricsResult(plain ?: parseLrc(synced).joinToString("\n") { it.text }.ifEmpty { null }, parseLrc(synced))
    }

    private fun search(title: String, artist: String, durationSec: Long): JSONObject? {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .apply { if (artist.isNotEmpty()) addQueryParameter("artist_name", artist) }
            .build()
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val arr = JSONArray(response.body?.string() ?: return null)
            val items = (0 until arr.length()).map { arr.getJSONObject(it) }
            fun hasSynced(o: JSONObject) = !o.isNull("syncedLyrics") && o.optString("syncedLyrics").isNotEmpty()
            fun hasPlain(o: JSONObject) = !o.isNull("plainLyrics") && o.optString("plainLyrics").isNotEmpty()
            val closeInTime = items.filter {
                durationSec <= 0 || abs(it.optDouble("duration", 0.0) - durationSec) <= 6
            }
            return closeInTime.firstOrNull { hasSynced(it) }
                ?: closeInTime.firstOrNull { hasPlain(it) }
                ?: items.firstOrNull { hasSynced(it) }
                ?: items.firstOrNull { hasPlain(it) }
        }
    }

    /** "[01:23.45] texto" -> linha com tempo em milissegundos. */
    fun parseLrc(lrc: String): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()
        val stamp = Regex("\\[(\\d+):(\\d+(?:\\.\\d+)?)]")
        val lines = ArrayList<LyricLine>()
        for (raw in lrc.lines()) {
            val matches = stamp.findAll(raw).toList()
            if (matches.isEmpty()) continue
            val text = raw.substring(matches.last().range.last + 1).trim()
            for (m in matches) {
                val minutes = m.groupValues[1].toLongOrNull() ?: continue
                val seconds = m.groupValues[2].toDoubleOrNull() ?: continue
                lines.add(LyricLine((minutes * 60_000 + seconds * 1000).toLong(), text))
            }
        }
        return lines.sortedBy { it.timeMs }
    }
}
