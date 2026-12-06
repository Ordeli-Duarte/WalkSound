package com.ordeliduarte.walksound.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Quantas vezes uma música foi ouvida e quando foi a última vez. */
data class PlayStat(
    val url: String,
    val title: String,
    val artist: String,
    val thumbnail: String?,
    val count: Int,
    val lastPlayed: Long
) {
    fun toTrack() = Track(url, title, artist, 0L, thumbnail)
}

/**
 * Guarda no celular (arquivo pequeno em JSON) o histórico de pesquisas
 * e o histórico de músicas ouvidas. Nada sai do aparelho.
 */
class LocalStore(context: Context) {

    private val file = File(context.filesDir, "walksound-data.json")
    private val searchList = ArrayList<String>()
    private val playMap = LinkedHashMap<String, PlayStat>()

    val searches: List<String> get() = searchList.toList()
    val plays: List<PlayStat> get() = playMap.values.toList()

    init {
        load()
    }

    @Synchronized
    fun addSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        searchList.removeAll { it.equals(q, ignoreCase = true) }
        searchList.add(0, q)
        while (searchList.size > MAX_SEARCHES) searchList.removeAt(searchList.size - 1)
        save()
    }

    @Synchronized
    fun removeSearch(query: String) {
        searchList.remove(query)
        save()
    }

    @Synchronized
    fun clearSearches() {
        searchList.clear()
        save()
    }

    @Synchronized
    fun recordPlay(track: Track) {
        if (track.url.isEmpty()) return
        val old = playMap[track.url]
        playMap[track.url] = PlayStat(
            url = track.url,
            title = track.title.ifEmpty { old?.title.orEmpty() },
            artist = track.artist.ifEmpty { old?.artist.orEmpty() },
            thumbnail = track.thumbnail ?: old?.thumbnail,
            count = (old?.count ?: 0) + 1,
            lastPlayed = System.currentTimeMillis()
        )
        save()
    }

    private fun load() {
        try {
            if (!file.exists()) return
            val root = JSONObject(file.readText())
            root.optJSONArray("searches")?.let { arr ->
                for (i in 0 until arr.length()) searchList.add(arr.getString(i))
            }
            root.optJSONArray("plays")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val url = o.getString("url")
                    playMap[url] = PlayStat(
                        url = url,
                        title = o.optString("title", ""),
                        artist = o.optString("artist", ""),
                        thumbnail = o.optString("thumb", "").ifEmpty { null },
                        count = o.optInt("count", 0),
                        lastPlayed = o.optLong("last", 0L)
                    )
                }
            }
        } catch (e: Exception) {
            searchList.clear()
            playMap.clear()
        }
    }

    private fun save() {
        try {
            val root = JSONObject()
            root.put("searches", JSONArray(searchList))
            val arr = JSONArray()
            playMap.values.forEach { p ->
                arr.put(
                    JSONObject()
                        .put("url", p.url)
                        .put("title", p.title)
                        .put("artist", p.artist)
                        .put("thumb", p.thumbnail ?: "")
                        .put("count", p.count)
                        .put("last", p.lastPlayed)
                )
            }
            root.put("plays", arr)
            file.writeText(root.toString())
        } catch (e: IOException) {
            // Sem espaço ou sem permissão: o app continua funcionando, só não guarda
        }
    }

    companion object {
        private const val MAX_SEARCHES = 30
    }
}
