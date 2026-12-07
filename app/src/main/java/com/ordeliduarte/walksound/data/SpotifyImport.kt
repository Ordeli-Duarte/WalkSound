package com.ordeliduarte.walksound.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SpotifyItem(val title: String, val artist: String)

data class SpotifyList(val name: String, val items: List<SpotifyItem>)

/**
 * Lê os NOMES das músicas de um link público do Spotify (playlist, álbum ou faixa).
 * O app não toca nada do Spotify: cada nome é procurado depois no YouTube Music.
 * Usa a página pública de incorporação, então pode parar de funcionar se o Spotify mudar algo.
 */
object SpotifyImport {

    private const val MAX_ITEMS = 100
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

    private val linkRegex = Regex("open\\.spotify\\.com/(?:intl-[a-z-]+/)?(playlist|album|track)/([A-Za-z0-9]+)")
    private val dataRegex = Regex(
        "<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>",
        RegexOption.DOT_MATCHES_ALL
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun isSpotifyLink(text: String) = linkRegex.containsMatchIn(text)

    /** Chamar fora da thread principal. Lança IOException se não conseguir ler. */
    fun fetch(link: String): SpotifyList {
        val match = linkRegex.find(link) ?: throw IOException("Link inválido")
        val type = match.groupValues[1]
        val id = match.groupValues[2]

        val request = Request.Builder()
            .url("https://open.spotify.com/embed/$type/$id")
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en")
            .build()
        val html = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body?.string() ?: throw IOException("Resposta vazia")
        }

        val json = dataRegex.find(html)?.groupValues?.get(1) ?: throw IOException("Sem dados na página")
        val entity = findObject(JSONObject(json), "entity") ?: throw IOException("Sem dados da lista")
        val name = entity.optString("name", entity.optString("title", ""))

        val items = ArrayList<SpotifyItem>()
        val list = entity.optJSONArray("trackList")
        if (list != null) {
            for (i in 0 until minOf(list.length(), MAX_ITEMS)) {
                val t = list.getJSONObject(i)
                val title = t.optString("title", "")
                if (title.isNotEmpty()) items.add(SpotifyItem(title, t.optString("subtitle", "")))
            }
        } else if (name.isNotEmpty()) {
            val artists = entity.optJSONArray("artists")
            val artist = if (artists != null && artists.length() > 0) {
                (0 until artists.length()).joinToString(", ") { artists.getJSONObject(it).optString("name", "") }
            } else {
                entity.optString("subtitle", "")
            }
            items.add(SpotifyItem(name, artist))
        }
        if (items.isEmpty()) throw IOException("Lista vazia")
        return SpotifyList(name.ifEmpty { "Spotify" }, items)
    }

    /** Procura em toda a árvore do JSON o primeiro objeto com a chave indicada. */
    private fun findObject(node: Any?, key: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(key)?.let { return it }
                for (k in node.keys()) {
                    findObject(node.opt(k), key)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findObject(node.opt(i), key)?.let { return it }
                }
            }
        }
        return null
    }
}
