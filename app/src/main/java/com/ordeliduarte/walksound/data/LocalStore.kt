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

/** Uma música baixada (ou que falhou ao baixar). */
data class DownloadItem(
    val url: String,
    val title: String,
    val artist: String,
    val thumbnail: String?,
    val coverUri: String?,
    val file: String,
    val size: Long,
    val addedAt: Long,
    val status: String,
    val error: String?
) {
    val isDone: Boolean get() = status == STATUS_DONE

    /** Usa a capa salva no aparelho quando existir (funciona sem internet). */
    fun toTrack() = Track(url, title, artist, 0L, coverUri ?: thumbnail)

    companion object {
        const val STATUS_DONE = "done"
        const val STATUS_FAILED = "failed"
    }
}

/**
 * Guarda no celular (arquivo pequeno em JSON) o histórico de pesquisas, o histórico
 * de músicas ouvidas e a lista de downloads. Nada sai do aparelho.
 */
class LocalStore private constructor(context: Context) {

    private val file = File(context.filesDir, "walksound-data.json")
    private val searchList = ArrayList<String>()
    private val playMap = LinkedHashMap<String, PlayStat>()
    private val downloadMap = LinkedHashMap<String, DownloadItem>()

    val searches: List<String> get() = synchronized(this) { searchList.toList() }
    val plays: List<PlayStat> get() = synchronized(this) { playMap.values.toList() }

    init {
        load()
    }

    // ---- Pesquisas ----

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

    // ---- Músicas ouvidas ----

    @Synchronized
    fun recordPlay(track: Track) {
        if (track.url.isEmpty()) return
        val old = playMap[track.url]
        // Mantém a capa da internet se a nova for um arquivo local (que pode ser apagado depois)
        val thumb = when {
            track.thumbnail == null -> old?.thumbnail
            track.thumbnail.startsWith("file:") && old?.thumbnail != null -> old.thumbnail
            else -> track.thumbnail
        }
        playMap[track.url] = PlayStat(
            url = track.url,
            title = track.title.ifEmpty { old?.title.orEmpty() },
            artist = track.artist.ifEmpty { old?.artist.orEmpty() },
            thumbnail = thumb,
            count = (old?.count ?: 0) + 1,
            lastPlayed = System.currentTimeMillis()
        )
        save()
    }

    // ---- Downloads ----

    @Synchronized
    fun downloads(): List<DownloadItem> = downloadMap.values.toList()

    @Synchronized
    fun getDownload(url: String): DownloadItem? = downloadMap[url]

    @Synchronized
    fun putDownload(item: DownloadItem) {
        downloadMap[item.url] = item
        save()
    }

    @Synchronized
    fun removeDownload(url: String) {
        downloadMap.remove(url)
        save()
    }

    @Synchronized
    fun clearDownloads() {
        downloadMap.clear()
        save()
    }

    // ---- Arquivo ----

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
            root.optJSONArray("downloads")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val url = o.getString("url")
                    downloadMap[url] = DownloadItem(
                        url = url,
                        title = o.optString("title", ""),
                        artist = o.optString("artist", ""),
                        thumbnail = o.optString("thumb", "").ifEmpty { null },
                        coverUri = o.optString("cover", "").ifEmpty { null },
                        file = o.optString("file", ""),
                        size = o.optLong("size", 0L),
                        addedAt = o.optLong("added", 0L),
                        status = o.optString("status", DownloadItem.STATUS_DONE),
                        error = o.optString("error", "").ifEmpty { null }
                    )
                }
            }
        } catch (e: Exception) {
            searchList.clear()
            playMap.clear()
            downloadMap.clear()
        }
    }

    private fun save() {
        try {
            val root = JSONObject()
            root.put("searches", JSONArray(searchList))

            val plays = JSONArray()
            playMap.values.forEach { p ->
                plays.put(
                    JSONObject()
                        .put("url", p.url)
                        .put("title", p.title)
                        .put("artist", p.artist)
                        .put("thumb", p.thumbnail ?: "")
                        .put("count", p.count)
                        .put("last", p.lastPlayed)
                )
            }
            root.put("plays", plays)

            val downloads = JSONArray()
            downloadMap.values.forEach { d ->
                downloads.put(
                    JSONObject()
                        .put("url", d.url)
                        .put("title", d.title)
                        .put("artist", d.artist)
                        .put("thumb", d.thumbnail ?: "")
                        .put("cover", d.coverUri ?: "")
                        .put("file", d.file)
                        .put("size", d.size)
                        .put("added", d.addedAt)
                        .put("status", d.status)
                        .put("error", d.error ?: "")
                )
            }
            root.put("downloads", downloads)

            file.writeText(root.toString())
        } catch (e: IOException) {
            // Sem espaço ou sem permissão: o app continua funcionando, só não guarda
        }
    }

    companion object {
        private const val MAX_SEARCHES = 30

        @Volatile
        private var instance: LocalStore? = null

        fun get(context: Context): LocalStore =
            instance ?: synchronized(this) {
                instance ?: LocalStore(context.applicationContext).also { instance = it }
            }
    }
}
