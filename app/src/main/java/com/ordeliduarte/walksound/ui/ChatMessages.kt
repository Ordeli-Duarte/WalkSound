package com.ordeliduarte.walksound.ui

import com.ordeliduarte.walksound.chat.MessageStatus
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.LocalContentColor
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Done
import androidx.compose.foundation.Canvas
import androidx.compose.ui.unit.sp
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.filled.Mic
import com.ordeliduarte.walksound.chat.VoiceRecorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import com.ordeliduarte.walksound.chat.ChatKeepAliveService
import androidx.compose.material3.Switch
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.delay
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import coil.request.CachePolicy
import coil.request.ImageRequest
import java.io.File
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.chat.ChatSummary
import com.ordeliduarte.walksound.chat.ChatViewModel
import com.ordeliduarte.walksound.chat.Content
import com.ordeliduarte.walksound.chat.Crypto
import com.ordeliduarte.walksound.chat.UiMessage
import com.ordeliduarte.walksound.data.PrivacyPrefs
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.player.PlayerViewModel

// ======================= Mensagens =======================

@Composable
internal fun MessageItem(message: UiMessage, vm: PlayerViewModel, onLongPress: () -> Unit) {
    when (val content = message.content) {
        null -> Bubble(message, onLongPress) {
            Text(
                stringResource(R.string.chat_cant_read),
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic
            )
        }
        is Content.Text -> Bubble(message, onLongPress) {
            if (content.quote.isNotEmpty()) {
                Text(
                    "↩ " + content.quote,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.alpha(0.7f).padding(bottom = 4.dp)
                )
            }
            Text(content.text)
        }
        is Content.Song -> Bubble(message, onLongPress) { SongCard(content.track, vm) }
        is Content.PlaylistShare -> Bubble(message, onLongPress) { PlaylistCard(content, vm) }
        is Content.CollabCreate -> SystemLine(stringResource(R.string.chat_collab_created, content.name))
        is Content.CollabAdd -> {
            val playlistName = vm.playlists.firstOrNull { it.id == "shared-${content.pid}" }?.name ?: "…"
            SystemLine(stringResource(R.string.chat_collab_added, playlistName, content.track.title))
        }
        is Content.Background -> SystemLine(stringResource(R.string.chat_bg_changed))
        // Não aparecem na conversa (o ViewModel já filtra)
        is Content.Profile, is Content.Wallpaper, is Content.Read, is Content.Delivered, is Content.Delete, is Content.Reaction, is Content.FilePart -> Unit
        is Content.Timer -> SystemLine(
            if (content.seconds > 0) stringResource(R.string.chat_temporary_on, timerLabel(content.seconds))
            else stringResource(R.string.chat_temporary_off)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Bubble(message: UiMessage, onLongPress: () -> Unit, content: @Composable () -> Unit) {
    val fromMe = message.fromMe
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromMe) Arrangement.End else Arrangement.Start) {
        Surface(
            shape = shape,
            color = if (fromMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = if (fromMe) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.widthIn(max = 300.dp).clip(shape).combinedClickable(onClick = {}, onLongClick = onLongPress)
        ) {
            Column(Modifier.padding(12.dp)) {
                content()
                val status = if (fromMe) message.status else null
                if (message.temporary || status != null) {
                    Row(Modifier.align(Alignment.End).padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (message.temporary) {
                            Icon(
                                Icons.Default.HourglassBottom,
                                contentDescription = stringResource(R.string.chat_temporary),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        if (message.temporary && status != null) Spacer(Modifier.width(6.dp))
                        if (status != null) StatusTicks(status)
                    }
                }
            }
        }
    }
}

/** Como no WhatsApp: relógio (esperando), um tracinho (enviada), dois (recebida) e dois azuis (vista). */
@Composable
internal fun StatusTicks(status: MessageStatus, modifier: Modifier = Modifier) {
    val base = LocalContentColor.current.copy(alpha = 0.6f)
    val label = stringResource(
        when (status) {
            MessageStatus.Pending -> R.string.status_pending
            MessageStatus.Sent -> R.string.status_sent
            MessageStatus.Delivered -> R.string.status_delivered
            MessageStatus.Seen -> R.string.status_seen
        }
    )
    when (status) {
        MessageStatus.Pending -> ClockIcon(base, modifier)
        MessageStatus.Sent -> Icon(Icons.Default.Done, contentDescription = label, tint = base, modifier = modifier.size(15.dp))
        MessageStatus.Delivered -> Icon(Icons.Default.DoneAll, contentDescription = label, tint = base, modifier = modifier.size(15.dp))
        MessageStatus.Seen -> Icon(Icons.Default.DoneAll, contentDescription = label, tint = Color(0xFF34B7F1), modifier = modifier.size(15.dp))
    }
}

/** Reloginho redondo e simples: um círculo com os dois ponteiros. */
@Composable
private fun ClockIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(12.dp)) {
        val stroke = 1.4.dp.toPx()
        drawCircle(color, radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
        val c = center
        drawLine(color, c, Offset(c.x, c.y - size.height * 0.28f), stroke, StrokeCap.Round)
        drawLine(color, c, Offset(c.x + size.width * 0.22f, c.y), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun SystemLine(text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)) {
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
internal fun SongCard(track: Track, vm: PlayerViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = track.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = if (track.url == vm.currentId) MaterialTheme.colorScheme.primary else Color.Unspecified
            )
            Text(track.artist.removeSuffix(" - Topic"), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Row {
        TextButton(onClick = { vm.playTracks(listOf(track), 0) }) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Text(stringResource(R.string.playlist_play))
        }
        TextButton(onClick = { vm.download(track) }) {
            Icon(Icons.Default.Download, contentDescription = null)
            Text(stringResource(R.string.menu_download))
        }
    }
}

@Composable
internal fun PlaylistCard(share: Content.PlaylistShare, vm: PlayerViewModel) {
    Text(stringResource(R.string.chat_playlist_card, share.name), fontWeight = FontWeight.SemiBold)
    Text(songsCountText(share.tracks.size), style = MaterialTheme.typography.bodySmall)
    Row {
        TextButton(onClick = { vm.playTracks(share.tracks, 0) }, enabled = share.tracks.isNotEmpty()) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
        }
        TextButton(onClick = { vm.savePlaylist(share.name, share.tracks) }, enabled = share.tracks.isNotEmpty()) {
            Text(stringResource(R.string.chat_save_playlist))
        }
        TextButton(onClick = { vm.downloadAll(share.tracks) }, enabled = share.tracks.isNotEmpty()) {
            Icon(Icons.Default.Download, contentDescription = stringResource(R.string.playlist_download_all))
        }
    }
}
