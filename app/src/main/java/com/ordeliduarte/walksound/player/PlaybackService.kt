package com.ordeliduarte.walksound.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.ordeliduarte.walksound.MainActivity
import com.ordeliduarte.walksound.audio.AudioEffects
import com.ordeliduarte.walksound.data.AudioFetcher
import com.ordeliduarte.walksound.data.WalkDownloader
import java.io.IOException

/** Toca a música em segundo plano e mostra os controles na notificação. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(WalkDownloader.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)

        // Os itens da fila guardam só o link da música (walksound://yt?u=...).
        // Na hora de tocar, o áudio é baixado para o cache e o player lê esse arquivo.
        val resolving = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, http)) { spec ->
            if (spec.uri.scheme == SCHEME) {
                val videoUrl = spec.uri.getQueryParameter("u")
                    ?: throw IOException("Link da música ausente")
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

        // Equalizador e saída de áudio acompanham o player
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioEffects.attach(applicationContext, audioSessionId)
            }
        })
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

        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Ao arrastar o app para fora da lista de recentes: pausa a música e encerra o serviço. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        AudioEffects.player = null
        AudioEffects.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    companion object {
        const val SCHEME = "walksound"
    }
}
