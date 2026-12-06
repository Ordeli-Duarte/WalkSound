package com.ordeliduarte.walksound.player

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.compose.runtime.getValue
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
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.data.YouTubeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Guarda o estado da busca e do player e fala com o serviço de reprodução. */
class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    // ---- Busca ----
    var query by mutableStateOf("")
    var results by mutableStateOf<List<Track>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var searchError by mutableStateOf<String?>(null)
        private set

    // ---- Player ----
    var hasMedia by mutableStateOf(false)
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
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var playbackError by mutableStateOf<String?>(null)
        private set

    private var controller: MediaController? = null
    private var tickJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            val detail = generateSequence<Throwable>(error) { it.cause }
                .mapNotNull { it.message }
                .lastOrNull()
                .orEmpty()
            playbackError = "Não foi possível tocar (${error.errorCodeName}). $detail".trim()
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
    }

    private fun sync(player: Player) {
        hasMedia = player.mediaItemCount > 0
        title = player.mediaMetadata.title?.toString().orEmpty()
        artist = player.mediaMetadata.artist?.toString().orEmpty()
        artwork = player.mediaMetadata.artworkUri?.toString()
        isPlaying = player.isPlaying
        buffering = player.playbackState == Player.STATE_BUFFERING
        shuffle = player.shuffleModeEnabled
        repeatMode = player.repeatMode
        durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        positionMs = player.currentPosition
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

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        searching = true
        searchError = null
        viewModelScope.launch {
            try {
                val found = withContext(Dispatchers.IO) { YouTubeSource.search(q) }
                results = found
                if (found.isEmpty()) searchError = "Nada encontrado."
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                searchError = "Não foi possível buscar. Verifique a internet e tente de novo."
            } finally {
                searching = false
            }
        }
    }

    /** Toca a lista de resultados a partir da música escolhida. */
    fun play(index: Int) {
        val c = controller ?: return
        playbackError = null
        val items = results.map { it.toMediaItem() }
        c.setMediaItems(items, index, 0L)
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

    override fun onCleared() {
        tickJob?.cancel()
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
}
