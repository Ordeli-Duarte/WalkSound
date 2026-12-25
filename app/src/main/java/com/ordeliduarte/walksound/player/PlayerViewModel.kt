package com.ordeliduarte.walksound.player

import com.ordeliduarte.walksound.data.Listen
import com.ordeliduarte.walksound.data.ListenLog
import com.ordeliduarte.walksound.data.containsSong
import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.chat.ChatRepository
import com.ordeliduarte.walksound.chat.Content
import com.ordeliduarte.walksound.data.ArtistItem
import com.ordeliduarte.walksound.data.AudioFetcher
import com.ordeliduarte.walksound.data.DownloadCenter
import com.ordeliduarte.walksound.data.DownloadItem
import com.ordeliduarte.walksound.data.LocalStore
import com.ordeliduarte.walksound.data.Lyrics
import com.ordeliduarte.walksound.data.LyricsResult
import com.ordeliduarte.walksound.data.Mix
import com.ordeliduarte.walksound.data.PlaybackPrefs
import com.ordeliduarte.walksound.data.PlayStat
import com.ordeliduarte.walksound.data.Playlist
import com.ordeliduarte.walksound.data.SpotifyImport
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.data.YouTubeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Guarda o estado da busca, do histórico, dos downloads, das recomendações e do player. */
class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val store = LocalStore.get(app)

    // ---- Busca e histórico ----
    var query by mutableStateOf("")
    private val searchPrefs = app.getSharedPreferences("search", android.content.Context.MODE_PRIVATE)
    /** Fonte da busca: false = YouTube Music, true = YouTube comum. */
    var youtubeSource by mutableStateOf(searchPrefs.getBoolean("youtube", false))
        private set
    /** Link de vídeo cujo resultado está na tela (fonte YouTube). */
    private var videoLink by mutableStateOf<String?>(null)
    private var searchJob: Job? = null

    val showingVideo: Boolean get() = youtubeSource && videoLink == query.trim()

    fun chooseSource(youtube: Boolean) {
        if (youtube == youtubeSource) return
        youtubeSource = youtube
        searchPrefs.edit().putBoolean("youtube", youtube).apply()
        searchJob?.cancel()
        importJob?.cancel()
        searching = false
        results = emptyList()
        artists = emptyList()
        searchError = null
        videoLink = null
        importState = ImportState.Idle
        if (query.isNotBlank() && !isImportLink(query)) search()
    }

    /** Link de um vídeo só (não é Spotify nem playlist). */
    private fun isSingleVideo(link: String): Boolean {
        if (SpotifyImport.isSpotifyLink(link)) return false
        val list = Regex("[?&]list=([\\w-]+)").find(link)?.groupValues?.get(1)
        return list == null || list.startsWith("RD")
    }

    /** Mostra o vídeo do link como resultado, para tocar ou baixar o áudio. */
    private fun openVideo(link: String) {
        videoLink = link
        searching = true
        searchError = null
        results = emptyList()
        artists = emptyList()
        searchJob = viewModelScope.launch {
            try {
                results = listOf(withContext(Dispatchers.IO) { YouTubeSource.linkInfo(link).first })
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                searchError = failureMessage()
            }
            searching = false
        }
    }

    /** Sem internet: mostra o erro de conexão; senão, a falha comum de busca. */
    private fun failureMessage(): Int {
        val manager = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java)
        val capabilities = manager?.getNetworkCapabilities(manager.activeNetwork)
        val online = capabilities?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        return if (online) R.string.search_failed else R.string.error_connection
    }

    var results by mutableStateOf<List<Track>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var searchError by mutableStateOf<Int?>(null)
        private set
    var searchHistory by mutableStateOf(store.searches)
        private set
    var artists by mutableStateOf<List<ArtistItem>>(emptyList())
        private set
    var importState by mutableStateOf<ImportState>(ImportState.Idle)
        private set

    // ---- Playlists ----
    var playlists by mutableStateOf(store.playlists())
        private set

    // ---- Histórico de músicas e recomendações ----
    var plays by mutableStateOf(store.plays)
        private set
    var mixes by mutableStateOf<List<Mix>>(emptyList())
        private set
    var recommended by mutableStateOf<List<Track>>(emptyList())
        private set
    private var recommendationKey = ""

    // ---- Downloads ----
    var downloads by mutableStateOf(store.downloads())
        private set
    var downloadedUrls by mutableStateOf(store.downloads().filter { it.isDone }.map { it.url }.toSet())
        private set
    var downloading by mutableStateOf<Set<String>>(emptySet())
        private set

    // ---- Player ----
    var hasMedia by mutableStateOf(false)
        private set
    var currentId by mutableStateOf("")
        private set
    var title by mutableStateOf("")
        private set
    var artist by mutableStateOf("")
        private set
    var artwork by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var buffering by mutableStateOf(false)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var playbackError by mutableStateOf<String?>(null)
        private set
    /** Playlist da biblioteca que está tocando agora (null se a fila veio de outro lugar). */
    var playingPlaylistId by mutableStateOf<String?>(null)
        private set

    // ---- Fila ----
    var queue by mutableStateOf<List<Track>>(emptyList())
        private set
    var queueIndex by mutableIntStateOf(0)
        private set
    private var smartJob: Job? = null

    // ---- Letra ----
    var lyrics by mutableStateOf<LyricsResult?>(null)
        private set
    var lyricsLoading by mutableStateOf(false)
        private set
    private var lyricsFor = ""

    private var controller: MediaController? = null
    private val resumePrefs = app.getSharedPreferences("resume", android.content.Context.MODE_PRIVATE)
    private var retriedId = ""
    private var prefetchedId = ""
    private var tickJob: Job? = null
    private var countJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(player)
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                syncQueue(player)
            }
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_IS_PLAYING_CHANGED
                )
            ) {
                saveResume(player)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            controller?.let {
                extendQueueIfNeeded(it)
                prefetchNext(it)
            }
            countJob?.cancel()
            val id = mediaItem?.mediaId.orEmpty()
            if (id.isEmpty()) return
            // Só conta como "ouvida" depois de 20 segundos na mesma música
            countJob = viewModelScope.launch {
                delay(20_000)
                val current = controller?.currentMediaItem
                if (current != null && current.mediaId == id) recordPlay(current, controller?.duration ?: -1L)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val detail = generateSequence<Throwable>(error) { it.cause }
                .mapNotNull { it.message }
                .lastOrNull()
                .orEmpty()
            val c = controller
            val id = c?.currentMediaItem?.mediaId.orEmpty()
            if (c != null && id.isNotEmpty() && retriedId != id) {
                // Primeira falha desta música: tenta de novo antes de avisar
                retriedId = id
                c.prepare()
                return
            }
            playbackError = "(${error.errorCodeName}) $detail".trim()
            if (c != null && c.hasNextMediaItem()) {
                // Não deixa a fila parada: pula para a próxima música
                c.seekToNextMediaItem()
                c.prepare()
                c.play()
            }
        }
    }

    init {
        val context = getApplication<Application>()
        PlaybackPrefs.init(context)
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            controller = future.get().also {
                it.addListener(listener)
                if (it.mediaItemCount == 0) restoreResume(it)
                sync(it)
                syncQueue(it)
            }
        }, ContextCompat.getMainExecutor(context))

        // Atualiza playlists e histórico quando algo muda (inclusive vindo do chat)
        viewModelScope.launch {
            store.changes.collect {
                playlists = store.playlists()
                plays = store.plays
            }
        }
        viewModelScope.launch { DownloadCenter.active.collect { downloading = it } }
        viewModelScope.launch { DownloadCenter.version.collect { refreshDownloads() } }
    }

    private fun sync(player: Player) {
        hasMedia = player.mediaItemCount > 0
        currentId = player.currentMediaItem?.mediaId.orEmpty()
        title = player.mediaMetadata.title?.toString().orEmpty()
        artist = player.mediaMetadata.artist?.toString().orEmpty()
        artwork = player.mediaMetadata.artworkUri?.toString()
        isPlaying = player.isPlaying
        if (player.isPlaying) {
            retriedId = ""
            playbackError = null
        }
        buffering = player.playbackState == Player.STATE_BUFFERING
        shuffle = player.shuffleModeEnabled
        repeatMode = player.repeatMode
        speed = player.playbackParameters.speed
        durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        positionMs = player.currentPosition
        queueIndex = player.currentMediaItemIndex
    }

    private fun syncQueue(player: Player) {
        queue = (0 until player.mediaItemCount).map { i ->
            val item = player.getMediaItemAt(i)
            Track(
                url = item.mediaId,
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                durationSec = 0L,
                thumbnail = item.mediaMetadata.artworkUri?.toString()
            )
        }
        queueIndex = player.currentMediaItemIndex
    }

    /**
     * Fila inteligente: quando chega na última música da fila, busca mais músicas do mesmo
     * artista (que ainda não estão na fila) e as adiciona, para a música não parar.
     */
    private fun extendQueueIfNeeded(player: Player) {
        if (!PlaybackPrefs.smartQueue) return
        if (player.shuffleModeEnabled || player.repeatMode != Player.REPEAT_MODE_OFF) return
        val count = player.mediaItemCount
        if (count == 0 || player.currentMediaItemIndex < count - 1) return
        if (smartJob?.isActive == true) return

        val current = player.currentMediaItem ?: return
        val seed = cleanArtist(current.mediaMetadata.artist?.toString().orEmpty())
            .ifEmpty { current.mediaMetadata.title?.toString().orEmpty() }
        if (seed.isEmpty()) return
        val inQueue = (0 until count).map { player.getMediaItemAt(it).mediaId }.toSet()

        smartJob = viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                try {
                    YouTubeSource.search(seed)
                } catch (e: Exception) {
                    emptyList()
                }
            }
            val fresh = found.filter { it.url !in inQueue }.take(10)
            if (fresh.isNotEmpty()) controller?.addMediaItems(fresh.map { it.toMediaItem() })
        }
    }

    /** Pula para uma música da fila. */
    fun jumpTo(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.seekToDefaultPosition(index)
        ensurePrepared(c)
        c.play()
    }

    /** Atualiza a posição de reprodução (usado pelo mini player para mostrar o progresso). */
    fun refreshPosition() {
        controller?.let {
            positionMs = it.currentPosition
            durationMs = it.duration.takeIf { d -> d != C.TIME_UNSET } ?: 0L
        }
    }

    /** Tira uma música da fila. */
    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        c.removeMediaItem(index)
    }

    /** Move uma música da fila (para cima ou para baixo). */
    fun moveInQueue(from: Int, to: Int) {
        val c = controller ?: return
        val last = c.mediaItemCount - 1
        if (from !in 0..last || to !in 0..last || from == to) return
        c.moveMediaItem(from, to)
    }

    private fun ensurePrepared(player: Player) {
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }

    /** Baixa antes o áudio da próxima música da fila, para a troca ser rápida. */
    private fun prefetchNext(player: Player) {
        if (!player.playWhenReady) return
        val idx = player.nextMediaItemIndex
        if (idx == C.INDEX_UNSET || idx !in 0 until player.mediaItemCount) return
        val url = player.getMediaItemAt(idx).mediaId
        if (url.isEmpty() || url == prefetchedId) return
        prefetchedId = url
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                AudioFetcher.get(context, url)
            } catch (e: Exception) {
                prefetchedId = ""
            }
        }
    }

    /** Guarda a fila e a posição para continuar de onde parou quando o app abrir de novo. */
    private fun saveResume(player: Player) {
        val count = player.mediaItemCount
        if (count == 0) return
        try {
            val array = JSONArray()
            for (i in 0 until minOf(count, 200)) {
                val item = player.getMediaItemAt(i)
                array.put(
                    JSONObject()
                        .put("url", item.mediaId)
                        .put("title", item.mediaMetadata.title?.toString().orEmpty())
                        .put("artist", item.mediaMetadata.artist?.toString().orEmpty())
                        .put("thumb", item.mediaMetadata.artworkUri?.toString().orEmpty())
                )
            }
            resumePrefs.edit()
                .putString("queue", array.toString())
                .putInt("index", player.currentMediaItemIndex)
                .putLong("position", player.currentPosition)
                .putString("playlist", playingPlaylistId)
                .apply()
        } catch (e: Exception) {
            // Se não der para guardar, o app só não retoma a fila
        }
    }

    /** Coloca de volta a última fila (sem tocar), se o player estiver vazio. */
    private fun restoreResume(player: Player) {
        try {
            val raw = resumePrefs.getString("queue", null) ?: return
            val array = JSONArray(raw)
            val items = (0 until array.length()).mapNotNull { i ->
                val o = array.getJSONObject(i)
                val url = o.optString("url")
                if (url.isEmpty()) return@mapNotNull null
                Track(
                    url = url,
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    durationSec = 0L,
                    thumbnail = o.optString("thumb").ifEmpty { null }
                ).toMediaItem()
            }
            if (items.isEmpty()) return
            val index = resumePrefs.getInt("index", 0).coerceIn(0, items.size - 1)
            player.setMediaItems(items, index, resumePrefs.getLong("position", 0L).coerceAtLeast(0L))
            playingPlaylistId = resumePrefs.getString("playlist", null)
        } catch (e: Exception) {
            // Dados antigos ou com problema: começa sem fila
        }
    }

    /** Relê os dados do aparelho (depois de restaurar um backup). */
    fun reloadFromStore() {
        searchHistory = store.searches
        plays = store.plays
        playlists = store.playlists()
        refreshDownloads()
        recommendationKey = ""
        mixes = emptyList()
        recommended = emptyList()
    }

    private fun recordPlay(item: MediaItem, durationMs: Long) {
        val meta = item.mediaMetadata
        // Anota no arquivo da retrospectiva (com o gênero, se der para descobrir)
        val context = getApplication<Application>()
        val artist = ListenLog.artistName(meta.artist?.toString().orEmpty())
        val title = meta.title?.toString().orEmpty()
        val seconds = if (durationMs > 0) durationMs / 1000 else 0L
        viewModelScope.launch(Dispatchers.IO) {
            val genre = ListenLog.genreOf(context, artist, title)
            ListenLog.append(context, Listen(System.currentTimeMillis(), artist, title, genre, seconds))
        }
        store.recordPlay(
            Track(
                url = item.mediaId,
                title = meta.title?.toString().orEmpty(),
                artist = meta.artist?.toString().orEmpty(),
                durationSec = 0L,
                thumbnail = meta.artworkUri?.toString()
            )
        )
        plays = store.plays
    }

    private fun refreshDownloads() {
        val all = store.downloads()
        downloads = all
        downloadedUrls = all.filter { it.isDone }.map { it.url }.toSet()
    }

    /** A tela avisa quando está visível: só atualizamos o progresso nesse caso (economiza bateria). */
    fun setVisible(visible: Boolean) {
        tickJob?.cancel()
        if (visible) {
            tickJob = viewModelScope.launch {
                while (true) {
                    controller?.let { positionMs = it.currentPosition }
                    delay(500)
                }
            }
        }
    }

    // ---------------- Busca ----------------

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searching = false
        videoLink = null
        val youtube = youtubeSource
        if (isImportLink(q)) {
            if (youtube && isSingleVideo(q)) {
                openVideo(q)
                return
            }
            importLink(q)
            return
        }
        importState = ImportState.Idle
        store.addSearch(q)
        searchHistory = store.searches
        searching = true
        searchError = null
        searchJob = viewModelScope.launch {
            try {
                // Músicas e artistas parecidos, ao mesmo tempo
                val (songs, similar) = coroutineScope {
                    val s = async(Dispatchers.IO) {
                        if (youtube) YouTubeSource.searchVideos(q) else YouTubeSource.search(q)
                    }
                    val a = async(Dispatchers.IO) {
                        try {
                            if (youtube) emptyList() else YouTubeSource.searchArtists(q, 5)
                        } catch (e: Exception) {
                            emptyList()
                        }
                    }
                    s.await() to a.await()
                }
                results = songs
                artists = similar
                if (songs.isEmpty()) searchError = R.string.search_not_found
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                searchError = failureMessage()
            }
            searching = false
        }
    }

    /** Apaga o texto da busca e tudo que dependia dele. */
    fun clearQuery() {
        query = ""
        results = emptyList()
        artists = emptyList()
        searchError = null
        importState = ImportState.Idle
    }

    fun searchFor(text: String) {
        query = text
        search()
    }

    fun removeFromHistory(text: String) {
        store.removeSearch(text)
        searchHistory = store.searches
    }

    fun clearHistory() {
        store.clearSearches()
        searchHistory = store.searches
    }

    // ---------------- Downloads ----------------

    fun download(track: Track) = DownloadCenter.enqueue(getApplication<Application>(), track)

    fun removeDownload(url: String) = DownloadCenter.remove(getApplication<Application>(), url)

    fun removeAllDownloads() = DownloadCenter.removeAll(getApplication<Application>())

    fun currentTrack() = Track(currentId, title, artist, durationMs / 1000, artwork)

    fun toggleDownloadCurrent() {
        if (currentId.isEmpty()) return
        if (currentId in downloadedUrls) removeDownload(currentId) else download(currentTrack())
    }

    // ---------------- Playlists ----------------

    private fun refreshPlaylists() {
        playlists = store.playlists()
    }

    fun createPlaylist(name: String, firstTrack: Track? = null): String {
        val p = store.createPlaylist(name, listOfNotNull(firstTrack))
        refreshPlaylists()
        return p.id
    }

    fun renamePlaylist(id: String, name: String) {
        store.renamePlaylist(id, name)
        refreshPlaylists()
    }

    fun deletePlaylist(id: String) {
        store.deletePlaylist(id)
        refreshPlaylists()
    }

    fun addToPlaylist(id: String, track: Track) {
        // Música que já está na playlist não entra de novo (nem é reenviada ao amigo)
        if (store.playlists().firstOrNull { it.id == id }?.tracks?.containsSong(track.url) == true) return
        store.addToPlaylist(id, listOf(track))
        refreshPlaylists()
        // Playlist em conjunto: avisa o amigo pelo chat (cifrado)
        val friend = store.playlists().firstOrNull { it.id == id }?.sharedWith
        val me = if (friend != null) ChatRepository.myId() else null
        if (friend != null && me != null) {
            viewModelScope.launch {
                try {
                    ChatRepository.send(ChatRepository.chatIdFor(me, friend), friend, Content.CollabAdd(id.removePrefix("shared-"), track))
                } catch (e: Exception) {
                    // sem internet agora: a música fica só na sua cópia
                }
            }
        }
    }

    fun removeFromPlaylist(id: String, url: String) {
        store.removeFromPlaylist(id, url)
        refreshPlaylists()
    }

    fun setPlaylistSort(id: String, sort: String) {
        store.setPlaylistSort(id, sort)
        refreshPlaylists()
    }

    fun reorderPlaylist(id: String, urls: List<String>) {
        store.reorderPlaylist(id, urls)
        refreshPlaylists()
    }

    var librarySort by mutableStateOf(store.librarySort)
        private set
    var libraryOrder by mutableStateOf(store.libraryOrder)
        private set

    fun updateLibrarySort(sort: String) {
        store.setLibrarySort(sort)
        librarySort = sort
    }

    fun reorderLibrary(ids: List<String>) {
        store.reorderLibrary(ids)
        libraryOrder = ids
    }

    var downloadedSort by mutableStateOf(store.downloadedSort)
        private set
    var downloadedOrder by mutableStateOf(store.downloadedOrder)
        private set

    fun updateDownloadedSort(sort: String) {
        store.setDownloadedSort(sort)
        downloadedSort = sort
    }

    fun reorderDownloaded(urls: List<String>) {
        store.reorderDownloaded(urls)
        downloadedOrder = urls
    }

    /** Salva uma lista de músicas (por exemplo, um álbum) como playlist. */
    fun savePlaylist(name: String, tracks: List<Track>) {
        store.createPlaylist(name, tracks)
        refreshPlaylists()
    }

    fun downloadAll(tracks: List<Track>) {
        tracks.forEach { download(it) }
    }

    // ---------------- Importação por link ----------------

    fun isImportLink(text: String): Boolean {
        val t = text.trim()
        if (!t.startsWith("http", ignoreCase = true)) return false
        return t.contains("youtube.com", true) || t.contains("youtu.be", true) || SpotifyImport.isSpotifyLink(t)
    }

    private var importJob: Job? = null

    /** Importa música, álbum ou playlist do YouTube / YouTube Music / Spotify para uma playlist nova. */
    fun importLink(link: String) {
        importJob?.cancel()
        importState = ImportState.Running(0, 0)
        importJob = viewModelScope.launch {
            try {
                importState = doImport(link.trim())
                refreshPlaylists()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                importState = ImportState.Failed(R.string.import_failed)
            }
        }
    }

    private suspend fun doImport(link: String): ImportState {
        if (SpotifyImport.isSpotifyLink(link)) {
            val list = try {
                withContext(Dispatchers.IO) { SpotifyImport.fetch(link) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                return ImportState.Failed(R.string.import_spotify_failed)
            }
            // Cada nome do Spotify é procurado no YouTube Music (pega o primeiro resultado)
            val matched = ArrayList<Track>()
            var missing = 0
            list.items.forEachIndexed { index, item ->
                importState = ImportState.Running(index, list.items.size)
                val found = withContext(Dispatchers.IO) {
                    try {
                        YouTubeSource.search("${item.artist} ${item.title}".trim()).firstOrNull()
                    } catch (e: Exception) {
                        null
                    }
                }
                if (found != null) matched.add(found) else missing++
            }
            if (matched.isEmpty()) return ImportState.Failed(R.string.import_failed)
            val playlist = store.createPlaylist(list.name, matched)
            return ImportState.Done(playlist.name, matched.size, missing)
        }

        // YouTube: playlist/álbum (tem "list=") ou música avulsa. Os "mixes" (RD...) são tratados como música.
        val listId = Regex("[?&]list=([\\w-]+)").find(link)?.groupValues?.get(1)
        if (listId != null && !listId.startsWith("RD")) {
            val (name, tracks) = withContext(Dispatchers.IO) { YouTubeSource.playlistTracks(link) }
            if (tracks.isEmpty()) return ImportState.Failed(R.string.import_failed)
            val playlist = store.createPlaylist(name, tracks)
            return ImportState.Done(playlist.name, tracks.size, 0)
        }

        val (track, isMusic) = withContext(Dispatchers.IO) { YouTubeSource.linkInfo(link) }
        // Vídeo comum só entra escolhendo a fonte YouTube
        if (!isMusic) return ImportState.Failed(R.string.import_not_music)
        val name = getApplication<Application>().getString(R.string.imported_songs)
        val existing = store.playlists().firstOrNull { it.name == name }
        if (existing != null) store.addToPlaylist(existing.id, listOf(track)) else store.createPlaylist(name, listOf(track))
        return ImportState.Done(name, 1, 0)
    }

    // ---------------- Letra ----------------

    /** Carrega a letra da música que está tocando (do aparelho, ou da internet se ainda não houver). */
    fun loadLyrics() {
        val id = currentId
        if (id.isEmpty() || lyricsFor == id) return
        lyricsFor = id
        lyrics = null
        lyricsLoading = true
        val t = title
        val a = artist
        val d = durationMs / 1000
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    Lyrics.load(getApplication<Application>(), id, t, a, d)
                } catch (e: Exception) {
                    null
                }
            }
            if (lyricsFor == id) {
                lyrics = result
                lyricsLoading = false
            }
        }
    }

    // ---------------- Recomendações ----------------

    /** Artistas que você mais ouve, dando um empurrão para os ouvidos recentemente. */
    private fun topArtists(): List<String> {
        val now = System.currentTimeMillis()
        val score = HashMap<String, Double>()
        for (p in plays) {
            val artistName = cleanArtist(p.artist)
            if (artistName.isEmpty()) continue
            val recent = if (now - p.lastPlayed < THREE_DAYS_MS) 3.0 else 0.0
            score[artistName] = (score[artistName] ?: 0.0) + p.count + recent
        }
        return score.entries.sortedByDescending { it.value }.take(3).map { it.key }
    }

    private fun cleanArtist(name: String) = name.removeSuffix(" - Topic").trim()

    /** Monta mixes e sugestões com base no que você ouve. Só refaz se o seu gosto mudou. */
    fun refreshRecommendations() {
        val artists = topArtists()
        if (artists.isEmpty()) return
        val key = artists.joinToString("|")
        if (key == recommendationKey) return
        recommendationKey = key

        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                artists.mapNotNull { a ->
                    try {
                        a to YouTubeSource.search(a)
                    } catch (e: Exception) {
                        null
                    }
                }
            }
            if (found.isEmpty()) {
                recommendationKey = "" // tenta de novo na próxima vez (talvez sem internet)
                return@launch
            }

            mixes = found
                .map { (a, tracks) -> Mix(a, tracks.take(25)) }
                .filter { it.tracks.isNotEmpty() }

            val already = plays.map { it.url }.toSet()
            val lists = found.map { (_, tracks) -> tracks.filter { it.url !in already } }
            val picked = LinkedHashMap<String, Track>()
            var i = 0
            while (picked.size < 20 && lists.any { i < it.size }) {
                lists.forEach { l -> if (i < l.size) picked.putIfAbsent(l[i].url, l[i]) }
                i++
            }
            recommended = picked.values.take(20)
        }
    }

    // ---------------- Reprodução ----------------

    /** Toca os resultados da busca a partir da música escolhida. */
    fun play(index: Int) = playTracks(results, index)

    /** Toca qualquer lista de músicas a partir da posição escolhida. */
    fun playTracks(tracks: List<Track>, index: Int, playlistId: String? = null) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        playbackError = null
        playingPlaylistId = playlistId
        c.setMediaItems(tracks.map { it.toMediaItem() }, index.coerceIn(0, tracks.size - 1), 0L)
        c.prepare()
        c.play()
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            ensurePrepared(c)
            c.play()
        }
    }

    fun next() { controller?.seekToNext() }

    fun previous() { controller?.seekToPrevious() }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
        positionMs = ms
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun cycleRepeat() {
        controller?.let {
            it.repeatMode = when (it.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    /** Muda a velocidade de reprodução (0,5× a 2×), mantendo o tom da voz. */
    fun changeSpeed(value: Float) {
        controller?.setPlaybackSpeed(value)
        speed = value
    }

    override fun onCleared() {
        controller?.let { saveResume(it) }
        tickJob?.cancel()
        countJob?.cancel()
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        super.onCleared()
    }

    private fun Track.toMediaItem(): MediaItem = PlaybackService.mediaItem(this)

    companion object {
        private const val THREE_DAYS_MS = 3L * 24 * 60 * 60 * 1000
    }
}

/** Situação da importação de um link. */
sealed interface ImportState {
    data object Idle : ImportState
    data class Running(val done: Int, val total: Int) : ImportState
    data class Done(val playlist: String, val added: Int, val missing: Int) : ImportState
    data class Failed(@StringRes val message: Int) : ImportState
}
