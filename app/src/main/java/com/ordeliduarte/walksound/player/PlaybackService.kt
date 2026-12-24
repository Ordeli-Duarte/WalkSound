package com.ordeliduarte.walksound.player

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import coil.imageLoader
import coil.request.ImageRequest
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.ordeliduarte.walksound.MainActivity
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.ErrorText
import com.ordeliduarte.walksound.audio.AudioEffects
import com.ordeliduarte.walksound.data.AudioFetcher
import com.ordeliduarte.walksound.data.LocalStore
import com.ordeliduarte.walksound.data.Loudness
import com.ordeliduarte.walksound.data.PlaybackPrefs
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.data.WalkDownloader
import com.ordeliduarte.walksound.widget.WalkWidget
import com.ordeliduarte.walksound.widget.WidgetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.pow

/**
 * Toca a música em segundo plano, mostra os controles na notificação, atualiza o widget,
 * aplica normalização de volume e transição suave, e oferece a biblioteca ao Android Auto.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var session: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private var meter: ListenMeter? = null
    private var baseVolume = 1f
    private var lastArtwork: String? = null
    private var coverJob: Job? = null

    // Roda a cada 100 ms enquanto toca, para a transição suave
    private val fadeTick = object : Runnable {
        override fun run() {
            val player = session?.player ?: return
            updateVolume(player)
            if (player.isPlaying) handler.postDelayed(this, 100)
        }
    }

    override fun onCreate() {
        super.onCreate()
        PlaybackPrefs.init(this)
        Loudness.init(this)
        AudioEffects.init(this)

        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(WalkDownloader.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)

        // Os itens da fila guardam só o link da música (walksound://yt?u=...).
        // Na hora de tocar, o áudio é baixado para o cache e o player lê esse arquivo.
        val resolving = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, http)) { spec ->
            if (spec.uri.scheme == SCHEME) {
                val videoUrl = spec.uri.getQueryParameter("u")
                    ?: throw IOException(ErrorText.get(R.string.err_missing_link, "The song link is missing"))
                val file = AudioFetcher.get(applicationContext, videoUrl)
                spec.withUri(Uri.fromFile(file))
            } else {
                spec
            }
        }

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolving))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioEffects.attach(applicationContext, audioSessionId)
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_IS_PLAYING_CHANGED
                    )
                ) {
                    applyLoudness(player)
                }
                if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
                    handler.removeCallbacks(fadeTick)
                    if (player.isPlaying) handler.post(fadeTick)
                }
                updateWidget(player)
            }
        })

        // Equalizador e saída de áudio acompanham o player
        AudioEffects.player = player
        AudioEffects.attach(applicationContext, player.audioSessionId)

        // Tocar na notificação abre o WalkSound
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        meter = ListenMeter(applicationContext, player).also { it.start() }

        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(openApp)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    /** Botões do widget da tela inicial. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = session?.player
        when (intent?.action) {
            WalkWidget.ACTION_TOGGLE -> player?.let {
                if (it.isPlaying) it.pause() else if (it.mediaItemCount > 0) it.play()
            }
            WalkWidget.ACTION_NEXT -> player?.seekToNext()
            WalkWidget.ACTION_PREVIOUS -> player?.seekToPrevious()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    /** Ao arrastar o app para fora da lista de recentes: pausa a música e encerra o serviço. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        WidgetState.reset()
        WalkWidget.refresh(applicationContext)
        AudioEffects.player = null
        AudioEffects.release()
        meter?.release()
        meter = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    // ---------------- Volume: normalização e transição suave ----------------

    private fun applyLoudness(player: Player) {
        val id = player.currentMediaItem?.mediaId
        val gain = if (PlaybackPrefs.normalize && id != null) Loudness.gainDb(id) else 0f
        if (gain < 0f) {
            baseVolume = 10.0.pow((gain / 20f).toDouble()).toFloat().coerceIn(0.05f, 1f)
            AudioEffects.setBoostMb(0)
        } else {
            baseVolume = 1f
            AudioEffects.setBoostMb((gain * 100).toInt())
        }
        updateVolume(player)
    }

    private fun updateVolume(player: Player) {
        val fadeMs = PlaybackPrefs.fadeSeconds * 1000L
        var factor = 1f
        if (fadeMs > 0 && player.mediaItemCount > 0) {
            val position = player.currentPosition
            val duration = player.duration
            factor = minOf(factor, (position / fadeMs.toFloat()).coerceIn(0f, 1f))
            if (duration != C.TIME_UNSET && duration > 0) {
                factor = minOf(factor, ((duration - position) / fadeMs.toFloat()).coerceIn(0f, 1f))
            }
        }
        player.volume = (baseVolume * factor).coerceIn(0f, 1f)
    }

    // ---------------- Widget ----------------

    private fun updateWidget(player: Player) {
        val meta = player.mediaMetadata
        WidgetState.title = meta.title?.toString().orEmpty()
        WidgetState.artist = meta.artist?.toString().orEmpty()
        WidgetState.playing = player.isPlaying
        val art = meta.artworkUri?.toString()
        if (art != lastArtwork) {
            lastArtwork = art
            loadCover(art)
        }
        WalkWidget.refresh(applicationContext)
    }

    private fun loadCover(url: String?) {
        coverJob?.cancel()
        if (url == null) {
            WidgetState.cover = null
            return
        }
        coverJob = scope.launch {
            val request = ImageRequest.Builder(applicationContext)
                .data(url)
                .size(160)
                .allowHardware(false)
                .build()
            val result = applicationContext.imageLoader.execute(request)
            WidgetState.cover = (result.drawable as? BitmapDrawable)?.bitmap
            WalkWidget.refresh(applicationContext)
        }
    }

    // ---------------- Android Auto: biblioteca ----------------

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(folder(ID_ROOT, "WalkSound"), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val store = LocalStore.get(applicationContext)
            val items: List<MediaItem> = when {
                parentId == ID_ROOT -> listOf(
                    folder(ID_RECENT, getString(R.string.home_recent)),
                    folder(ID_DOWNLOADED, getString(R.string.dl_downloaded)),
                    folder(ID_PLAYLISTS, getString(R.string.auto_playlists))
                )
                parentId == ID_RECENT ->
                    store.plays.sortedByDescending { it.lastPlayed }.take(30).map { playable(it.toTrack()) }
                parentId == ID_DOWNLOADED ->
                    store.downloads().filter { it.isDone }.map { playable(it.toTrack()) }
                parentId == ID_PLAYLISTS ->
                    store.playlists().map { folder(PLAYLIST_PREFIX + it.id, it.name) }
                parentId.startsWith(PLAYLIST_PREFIX) ->
                    store.playlists().firstOrNull { it.id == parentId.removePrefix(PLAYLIST_PREFIX) }
                        ?.tracks?.map { playable(it) } ?: emptyList()
                else -> emptyList()
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val track = trackFor(mediaId)
            return if (track != null) {
                Futures.immediateFuture(LibraryResult.ofItem(playable(track), null))
            } else {
                Futures.immediateFuture(LibraryResult.ofItem(folder(mediaId, mediaId), null))
            }
        }

        /** O Android Auto pede músicas só pelo identificador; aqui completamos com o link e os dados. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val resolved = mediaItems.map { item ->
                if (item.localConfiguration != null) {
                    item
                } else {
                    playable(
                        trackFor(item.mediaId) ?: Track(
                            url = item.mediaId,
                            title = item.mediaMetadata.title?.toString().orEmpty(),
                            artist = item.mediaMetadata.artist?.toString().orEmpty(),
                            durationSec = 0L,
                            thumbnail = null
                        )
                    )
                }
            }
            return Futures.immediateFuture(resolved.toMutableList())
        }
    }

    private fun trackFor(id: String): Track? {
        val store = LocalStore.get(applicationContext)
        store.downloads().firstOrNull { it.url == id }?.let { return it.toTrack() }
        store.plays.firstOrNull { it.url == id }?.let { return it.toTrack() }
        store.playlists().forEach { playlist ->
            playlist.tracks.firstOrNull { it.url == id }?.let { return it }
        }
        return null
    }

    private fun folder(id: String, title: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build()
            )
            .build()

    private fun playable(track: Track): MediaItem = mediaItem(track)

    companion object {
        const val SCHEME = "walksound"

        private const val ID_ROOT = "root"
        private const val ID_RECENT = "recent"
        private const val ID_DOWNLOADED = "downloaded"
        private const val ID_PLAYLISTS = "playlists"
        private const val PLAYLIST_PREFIX = "playlist:"

        /** Item de fila para uma música (usado pelo app e pelo Android Auto). */
        fun mediaItem(track: Track): MediaItem {
            val uri = Uri.Builder()
                .scheme(SCHEME)
                .authority("yt")
                .appendQueryParameter("u", track.url)
                .build()
            val meta = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist.removeSuffix(" - Topic"))
                .setArtworkUri(track.thumbnail?.let { Uri.parse(it) })
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build()
            return MediaItem.Builder()
                .setMediaId(track.url)
                .setUri(uri)
                .setMediaMetadata(meta)
                .build()
        }
    }
}
