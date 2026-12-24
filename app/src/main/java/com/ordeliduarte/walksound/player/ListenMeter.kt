package com.ordeliduarte.walksound.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.ordeliduarte.walksound.data.ListenLog
import com.ordeliduarte.walksound.data.ListenTime
import java.util.concurrent.Executors

/**
 * Mede o tempo realmente ouvido: conta só enquanto o áudio está tocando (sem pausas nem
 * carregamento) e soma na música certa. Roda no serviço, então continua com a tela apagada.
 */
class ListenMeter(private val context: Context, private val player: Player) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var item: MediaItem? = player.currentMediaItem
    private var startedAt = 0L

    private val tick = object : Runnable {
        override fun run() {
            settle()
            if (startedAt != 0L) handler.postDelayed(this, 15_000)
        }
    }

    fun start() {
        player.addListener(this)
        if (player.isPlaying) begin()
    }

    private fun begin() {
        if (startedAt != 0L) return
        startedAt = SystemClock.elapsedRealtime()
        handler.postDelayed(tick, 15_000)
    }

    /** Passa para o contador o tempo ouvido desde a última vez. */
    private fun settle() {
        if (startedAt == 0L) return
        val now = SystemClock.elapsedRealtime()
        val ms = now - startedAt
        startedAt = now
        val meta = item?.mediaMetadata ?: return
        if (ms <= 0) return
        ListenTime.add(
            context,
            ListenLog.artistName(meta.artist?.toString().orEmpty()),
            meta.title?.toString().orEmpty(),
            ms
        )
    }

    private fun end() {
        settle()
        startedAt = 0L
        handler.removeCallbacks(tick)
        io.execute { ListenTime.flush(context) }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) begin() else end()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        settle() // o tempo até aqui é da música anterior
        item = mediaItem
    }

    fun release() {
        player.removeListener(this)
        settle()
        startedAt = 0L
        handler.removeCallbacks(tick)
        ListenTime.flush(context)
        io.shutdown()
    }
}
