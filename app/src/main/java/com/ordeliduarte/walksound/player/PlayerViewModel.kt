package com.ordeliduarte.walksound.player

import android.app.Application
import android.content.ComponentName
import android.net.Uri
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
import com.ordeliduarte.walksound.data.DownloadCenter
import com.ordeliduarte.walksound.data.DownloadItem
import com.ordeliduarte.walksound.data.LocalStore
import com.ordeliduarte.walksound.data.Lyrics
import com.ordeliduarte.walksound.data.LyricsResult
import com.ordeliduarte.walksound.data.Mix
import com.ordeliduarte.walksound.data.PlayStat
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.data.YouTubeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Guarda o estado da busca, do histórico, dos downloads, das recomendações e do player. */
class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val store = LocalStore.get(app)

    // ---- Busca e histórico ----
    var query by mutableStateOf("")
    var results by mutableStateOf<List<Track>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var searchError by mutableStateOf<Int?>(null)
        private set
    var searchHistory by mutableStateOf(store.searches)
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

    // ---- Letra ----
    var lyrics by mutableStateOf<LyricsResult?>(null)
        private set
    var lyricsLoading by mutableStateOf(false)
        private set
    private var lyricsFor = ""

    private var controller: MediaController? = null
    private var tickJob: Job? = null
    private var countJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(player)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            countJob?.cancel()
            val id = mediaItem?.mediaId.orEmpty()
            if (id.isEmpty()) return
            // Só conta como "ouvida" depois de 20 segundos na mesma música
            countJob = viewModelScope.launch {
                delay(20_000)
                val current = controller?.currentMediaItem
                if (current != null && current.mediaId == id) recordPlay(current)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val detail = generateSequence<Throwable>(error) { it.cause }
                .mapNotNull { it.message }
                .lastOrNull()
                .orEmpty()
            playbackError = "(${error.errorCodeName}) $detail".trim()
        }
    }

    init {
        val context = getApplication<Application>()
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            controller = future.get().also {
                it.addListener(listener)
                sync(it)
            }
        }, ContextCompat.getMainExecutor(context))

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
        buffering = player.playbackState == Player.STATE_BUFFERING
        shuffle = player.shuffleModeEnabled
        repeatMode = player.repeatMode
        speed = player.playbackParameters.speed
        durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        positionMs = player.currentPosition
    }

    private fun recordPlay(item: MediaItem) {
        val meta = item.mediaMetadata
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
        store.addSearch(q)
        searchHistory = store.searches
        searching = true
        searchError = null
        viewModelScope.launch {
            try {
                val found = withContext(Dispatchers.IO) { YouTubeSource.search(q) }
                results = found
                if (found.isEmpty()) searchError = R.string.search_not_found
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                searchError = R.string.search_failed
            } finally {
                searching = false
            }
        }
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
    fun playTracks(tracks: List<Track>, index: Int) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        playbackError = null
        c.setMediaItems(tracks.map { it.toMediaItem() }, index.coerceIn(0, tracks.size - 1), 0L)
        c.prepare()
        c.play()
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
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
        tickJob?.cancel()
        countJob?.cancel()
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        super.onCleared()
    }

    private fun Track.toMediaItem(): MediaItem {
        val uri = Uri.Builder()
            .scheme(PlaybackService.SCHEME)
            .authority("yt")
            .appendQueryParameter("u", url)
            .build()
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(thumbnail?.let { Uri.parse(it) })
            .build()
        return MediaItem.Builder()
            .setMediaId(url)
            .setUri(uri)
            .setMediaMetadata(meta)
            .build()
    }

    companion object {
        private const val THREE_DAYS_MS = 3L * 24 * 60 * 60 * 1000
    }
}
