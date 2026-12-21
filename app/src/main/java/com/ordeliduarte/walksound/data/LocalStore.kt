package com.ordeliduarte.walksound.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import java.util.UUID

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

/** Playlist criada pelo usuário (ou importada). */
data class Playlist(
    val id: String,
    val name: String,
    val tracks: List<Track>,
    val createdAt: Long,
    /** ID do amigo, quando é uma playlist em conjunto do chat (senão, null). */
    val sharedWith: String? = null,
    /** Ordem escolhida na tela (custom, az, newest, oldest, played). */
    val sort: String = "custom",
    /** Quando cada música entrou na playlist. */
    val addedAt: Map<String, Long> = emptyMap(),
    /** Playlist em conjunto: quem pôs cada música ("me" ou "other"), pela chave da música. */
    val adders: Map<String, String> = emptyMap()
)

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
 * de músicas ouvidas, as playlists e a lista de downloads. Nada sai do aparelho.
 */
class LocalStore private constructor(context: Context) {

    private val file = File(context.filesDir, "walksound-data.json")
    private val searchList = ArrayList<String>()
    private val playMap = LinkedHashMap<String, PlayStat>()
    private val downloadMap = LinkedHashMap<String, DownloadItem>()
    private val playlistMap = LinkedHashMap<String, Playlist>()

    private var playlistSortValue = "custom"
    private val playlistOrder = ArrayList<String>()

    val librarySort: String get() = synchronized(this) { playlistSortValue }
    val libraryOrder: List<String> get() = synchronized(this) { playlistOrder.toList() }

    private var downloadedSortValue = "newest"
    private val downloadOrder = ArrayList<String>()

    val downloadedSort: String get() = synchronized(this) { downloadedSortValue }
    val downloadedOrder: List<String> get() = synchronized(this) { downloadOrder.toList() }

    /** Sobe a cada mudança salva; as telas usam para se atualizar. */
    val changes = MutableStateFlow(0)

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

    // ---- Playlists ----

    @Synchronized
    fun playlists(): List<Playlist> = playlistMap.values.sortedByDescending { it.createdAt }

    @Synchronized
    fun createPlaylist(name: String, tracks: List<Track> = emptyList()): Playlist {
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { "Playlist" },
            tracks = tracks.distinctBy { it.url },
            createdAt = System.currentTimeMillis(),
            addedAt = stamps(tracks)
        )
        playlistMap[playlist.id] = playlist
        save()
        return playlist
    }

    @Synchronized
    fun renamePlaylist(id: String, name: String) {
        val p = playlistMap[id] ?: return
        playlistMap[id] = p.copy(name = name.trim().ifEmpty { p.name })
        save()
    }

    @Synchronized
    fun deletePlaylist(id: String) {
        playlistMap.remove(id)
        save()
    }

    @Synchronized
    fun addToPlaylist(id: String, tracks: List<Track>) {
        val p = playlistMap[id] ?: return
        val added = tracks.filter { !p.tracks.containsSong(it.url) }.distinctBy { songKey(it.url) }
        playlistMap[id] = p.copy(
            tracks = p.tracks + added,
            addedAt = p.addedAt + stamps(added),
            // Em playlist conjunta, o que eu adiciono aqui fica marcado como meu
            adders = if (p.sharedWith != null) p.adders + added.associate { songKey(it.url) to "me" } else p.adders
        )
        save()
    }

    @Synchronized
    fun removeFromPlaylist(id: String, url: String) {
        val p = playlistMap[id] ?: return
        playlistMap[id] = p.copy(tracks = p.tracks.filter { it.url != url })
        save()
    }

    @Synchronized
    fun setPlaylistSort(id: String, sort: String) {
        val p = playlistMap[id] ?: return
        playlistMap[id] = p.copy(sort = sort)
        save()
    }

    /** Guarda a ordem montada arrastando as músicas. */
    @Synchronized
    fun reorderPlaylist(id: String, urls: List<String>) {
        val p = playlistMap[id] ?: return
        val position = urls.withIndex().associate { it.value to it.index }
        playlistMap[id] = p.copy(tracks = p.tracks.sortedBy { position[it.url] ?: Int.MAX_VALUE })
        save()
    }

    @Synchronized
    fun setLibrarySort(sort: String) {
        playlistSortValue = sort
        save()
    }

    @Synchronized
    fun reorderLibrary(ids: List<String>) {
        playlistOrder.clear()
        playlistOrder.addAll(ids)
        save()
    }

    @Synchronized
    fun setDownloadedSort(sort: String) {
        downloadedSortValue = sort
        save()
    }

    @Synchronized
    fun reorderDownloaded(urls: List<String>) {
        downloadOrder.clear()
        downloadOrder.addAll(urls)
        save()
    }

    /** Uma marca de tempo por música, preservando a sequência em que foram adicionadas. */
    private fun stamps(tracks: List<Track>): Map<String, Long> {
        val now = System.currentTimeMillis()
        return tracks.withIndex().associate { it.value.url to now + it.index }
    }

    // ---- Playlists em conjunto (chat) ----

    /** Cria, se ainda não existir, a cópia local de uma playlist em conjunto. */
    @Synchronized
    fun ensureSharedPlaylist(pid: String, name: String, otherId: String) {
        val id = "shared-$pid"
        if (playlistMap.containsKey(id)) return
        playlistMap[id] = Playlist(id, name.trim().ifEmpty { "Playlist" }, emptyList(), System.currentTimeMillis(), otherId)
        save()
    }

    @Synchronized
    fun addToSharedPlaylist(pid: String, track: Track, otherId: String) {
        val id = "shared-$pid"
        if (!playlistMap.containsKey(id)) {
            playlistMap[id] = Playlist(id, "Playlist", emptyList(), System.currentTimeMillis(), otherId)
        }
        val p = playlistMap.getValue(id)
        if (!p.tracks.containsSong(track.url)) {
            playlistMap[id] = p.copy(
                tracks = p.tracks + track,
                addedAt = p.addedAt + stamps(listOf(track)),
                adders = p.adders + (songKey(track.url) to "other")
            )
        }
        save()
    }

    // ---- Backup ----

    /** Dados para o backup: pesquisas, músicas ouvidas e playlists (sem os downloads). */
    @Synchronized
    fun exportJson(): JSONObject = buildJson(includeDownloads = false)

    /** Substitui pesquisas, músicas ouvidas e playlists pelos dados do backup. */
    @Synchronized
    fun importJson(root: JSONObject) {
        searchList.clear()
        playMap.clear()
        playlistMap.clear()
        applyJson(root, includeDownloads = false)
        save()
    }

    // ---- Arquivo ----

    private fun load() {
        try {
            if (!file.exists()) return
            applyJson(JSONObject(file.readText()), includeDownloads = true)
        } catch (e: Exception) {
            // Guarda uma cópia do arquivo com problema antes de começar do zero
            try {
                file.copyTo(File(file.path + ".corrupt"), overwrite = true)
            } catch (_: Exception) {
            }
            searchList.clear()
            playMap.clear()
            downloadMap.clear()
            playlistMap.clear()
        }
    }

    private fun applyJson(root: JSONObject, includeDownloads: Boolean) {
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
        if (includeDownloads) {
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
        }
        playlistSortValue = root.optString("plSort", "custom")
        root.optJSONArray("plOrder")?.let { arr ->
            playlistOrder.clear()
            for (i in 0 until arr.length()) playlistOrder.add(arr.getString(i))
        }
        downloadedSortValue = root.optString("dlSort", "newest")
        root.optJSONArray("dlOrder")?.let { arr ->
            downloadOrder.clear()
            for (i in 0 until arr.length()) downloadOrder.add(arr.getString(i))
        }
        root.optJSONArray("playlists")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.getString("id")
                val tracks = ArrayList<Track>()
                val added = HashMap<String, Long>()
                val adders = HashMap<String, String>()
                val created = o.optLong("created", 0L)
                o.optJSONArray("tracks")?.let { ta ->
                    for (j in 0 until ta.length()) {
                        val t = ta.getJSONObject(j)
                        // Playlists antigas não tinham a data: usa a posição
                        added[t.getString("url")] = t.optLong("added", created + j)
                        t.optString("by", "").takeIf { it.isNotEmpty() }?.let { adders[songKey(t.getString("url"))] = it }
                        tracks.add(
                            Track(
                                url = t.getString("url"),
                                title = t.optString("title", ""),
                                artist = t.optString("artist", ""),
                                durationSec = t.optLong("dur", 0L),
                                thumbnail = t.optString("thumb", "").ifEmpty { null }
                            )
                        )
                    }
                }
                playlistMap[id] = Playlist(
                    id, o.optString("name", "Playlist"), tracks, o.optLong("created", 0L),
                    o.optString("shared", "").ifEmpty { null },
                    o.optString("sort", "custom"),
                    added,
                    adders
                )
            }
        }
    }

    private fun buildJson(includeDownloads: Boolean): JSONObject {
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

        if (includeDownloads) {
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
        }

        val playlists = JSONArray()
        playlistMap.values.forEach { p ->
            val ta = JSONArray()
            p.tracks.forEach { t ->
                ta.put(
                    JSONObject()
                        .put("url", t.url)
                        .put("title", t.title)
                        .put("artist", t.artist)
                        .put("dur", t.durationSec)
                        .put("added", p.addedAt[t.url] ?: p.createdAt)
                        .put("by", p.adders[songKey(t.url)] ?: "")
                        .put("thumb", t.thumbnail ?: "")
                )
            }
            playlists.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("created", p.createdAt)
                    .put("shared", p.sharedWith ?: "")
                    .put("sort", p.sort)
                    .put("tracks", ta)
            )
        }
        root.put("playlists", playlists)
        root.put("plSort", playlistSortValue)
        root.put("plOrder", JSONArray(playlistOrder))
        root.put("dlSort", downloadedSortValue)
        root.put("dlOrder", JSONArray(downloadOrder))
        return root
    }

    private fun save() {
        try {
            // Grava num arquivo temporário e só então troca o original: se o app for fechado no
            // meio da gravação, os dados antigos continuam intactos
            val temp = File(file.path + ".tmp")
            temp.writeText(buildJson(includeDownloads = true).toString())
            if (!temp.renameTo(file)) {
                file.writeText(temp.readText())
                temp.delete()
            }
            changes.value = changes.value + 1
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
