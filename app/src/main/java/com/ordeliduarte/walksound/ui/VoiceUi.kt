package com.ordeliduarte.walksound.ui

import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.chat.VoiceRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

private const val MAX_VOICE_MS = 15 * 60_000L

private fun clock(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** Barra de gravação: apagar, tempo, ondas do som, pausar/continuar e enviar. */
@Composable
fun RecordingBar(recorder: VoiceRecorder, modifier: Modifier = Modifier, onCancel: () -> Unit, onSend: (File) -> Unit) {
    var elapsed by remember { mutableLongStateOf(0L) }
    var paused by remember { mutableStateOf(false) }
    val levels = remember { mutableStateOf(List(36) { 0f }) }

    fun finish() {
        val file = recorder.stop()
        if (file == null) onCancel() else onSend(file)
    }

    LaunchedEffect(Unit) {
        while (true) {
            elapsed = recorder.elapsedMs()
            paused = recorder.paused
            levels.value = levels.value.drop(1) + recorder.level()
            if (elapsed >= MAX_VOICE_MS) {
                finish()
                break
            }
            delay(100)
        }
    }

    Row(modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { recorder.cancel(); onCancel() }) {
            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.voice_cancel), tint = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.size(width = 4.dp, height = 0.dp))
        Spacer(Modifier.size(10.dp).background(if (paused) Color.Gray else Color.Red, CircleShape))
        Text(clock(elapsed), modifier = Modifier.padding(horizontal = 8.dp))
        val bar = MaterialTheme.colorScheme.primary
        Canvas(Modifier.weight(1f).height(32.dp)) {
            val list = levels.value
            val step = size.width / list.size
            list.forEachIndexed { i, level ->
                val h = max(3f, level * size.height)
                val x = i * step + step / 2
                drawLine(bar, Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2), strokeWidth = step * 0.6f)
            }
        }
        IconButton(onClick = { if (recorder.paused) recorder.resume() else recorder.pause() }) {
            Icon(
                if (paused) Icons.Default.Mic else Icons.Default.Pause,
                contentDescription = stringResource(if (paused) R.string.voice_resume else R.string.voice_pause)
            )
        }
        IconButton(onClick = { finish() }) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.chat_send), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Só uma mensagem de voz toca por vez. */
private object VoicePlayback {
    var player: MediaPlayer? = null
    var owner: String? = null

    fun stop() {
        try {
            player?.release()
        } catch (e: Exception) {
            // já liberado
        }
        player = null
        owner = null
    }
}

/** Mensagem de voz: botão de tocar, barra de progresso e duração. */
@Composable
fun VoiceBubble(file: File, onStart: () -> Unit) {
    val key = file.path
    var total by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(key) {
        total = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(key)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } catch (e: Exception) {
                0L
            } finally {
                retriever.release()
            }
        }
    }
    LaunchedEffect(playing) {
        while (playing) {
            val player = VoicePlayback.player
            if (VoicePlayback.owner != key || player == null) {
                playing = false
                progress = 0f
                break
            }
            progress = if (total > 0) player.currentPosition.toFloat() / total else 0f
            delay(100)
        }
    }
    DisposableEffect(key) {
        onDispose { if (VoicePlayback.owner == key) VoicePlayback.stop() }
    }

    Row(Modifier.width(220.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            if (playing) {
                VoicePlayback.stop()
                playing = false
                progress = 0f
            } else {
                onStart()
                VoicePlayback.stop()
                try {
                    val player = MediaPlayer().apply {
                        setDataSource(key)
                        prepare()
                        setOnCompletionListener { VoicePlayback.stop() }
                        start()
                    }
                    VoicePlayback.player = player
                    VoicePlayback.owner = key
                    playing = true
                } catch (e: Exception) {
                    VoicePlayback.stop()
                }
            }
        }) {
            Icon(
                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = stringResource(if (playing) R.string.voice_pause_play else R.string.voice_play)
            )
        }
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f))
        Text(clock(total), modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelSmall)
    }
}
