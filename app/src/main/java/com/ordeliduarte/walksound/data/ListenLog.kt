package com.ordeliduarte.walksound.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Uma música ouvida. [genre] vazio = ainda não descoberto. */
data class Listen(val timeMs: Long, val artist: String, val title: String, val genre: String, val seconds: Long)

/**
 * Registro leve (TXT) de tudo o que foi ouvido, para a retrospectiva do ano.
 * Fica em files/wrapped, que "Limpar cache" não apaga. Cada linha: hora, artista, música, gênero, segundos.
 */
object ListenLog {
    private fun dir(context: Context) = File(context.filesDir, "wrapped").apply { mkdirs() }
    fun file(context: Context) = File(dir(context), "listens.txt")
    private fun genres(context: Context) = File(dir(context), "genres.txt")

    private fun clean(text: String) = text.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    @Synchronized
    fun append(context: Context, listen: Listen) {
        file(context).appendText(
            listOf(listen.timeMs, clean(listen.artist), clean(listen.title), clean(listen.genre), listen.seconds)
                .joinToString("\t") + "\n"
        )
    }

    @Synchronized
    fun readAll(context: Context): List<Listen> {
        val f = file(context)
        if (!f.exists()) return emptyList()
        return f.readLines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 5) null else Listen(p[0].toLongOrNull() ?: return@mapNotNull null, p[1], p[2], p[3], p[4].toLongOrNull() ?: 0L)
        }
    }

    @Synchronized
    fun rewrite(context: Context, all: List<Listen>) {
        val temp = File(file(context).path + ".tmp")
        temp.writeText(all.joinToString("") { l ->
            listOf(l.timeMs, clean(l.artist), clean(l.title), clean(l.genre), l.seconds).joinToString("\t") + "\n"
        })
        temp.renameTo(file(context))
    }

    // ---- Gêneros (descobertos pela busca pública do iTunes, uma vez por artista) ----

    @Synchronized
    private fun cached(context: Context, artist: String): String? =
        genres(context).takeIf { it.exists() }?.readLines()
            ?.map { it.split('\t') }?.firstOrNull { it.size >= 2 && it[0].equals(artist, ignoreCase = true) }?.get(1)

    @Synchronized
    private fun remember(context: Context, artist: String, genre: String) {
        genres(context).appendText(clean(artist) + "\t" + clean(genre) + "\n")
    }

    /** Gênero do artista: do arquivo de memória ou, com internet, da busca. Vazio se não achar. */
    fun genreOf(context: Context, artist: String, title: String): String {
        cached(context, artist)?.let { return it }
        val found = try {
            val term = URLEncoder.encode("$artist $title", "UTF-8")
            val connection = URL("https://itunes.apple.com/search?term=$term&entity=song&limit=1").openConnection() as HttpURLConnection
            connection.connectTimeout = 4000
            connection.readTimeout = 4000
            val json = connection.inputStream.bufferedReader().use { it.readText() }
            JSONObject(json).optJSONArray("results")?.optJSONObject(0)?.optString("primaryGenreName").orEmpty()
        } catch (e: Exception) {
            return "" // sem internet agora: tenta depois
        }
        if (found.isNotEmpty()) remember(context, artist, found)
        return found
    }

    fun artistName(raw: String) = raw.removeSuffix(" - Topic").trim().ifEmpty { "?" }
}
