package com.ordeliduarte.walksound.ui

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

// ======================= Apagar e mensagens temporárias =======================

internal val TIMER_OPTIONS = listOf(0L, 3_600L, 86_400L, 604_800L)

@Composable
internal fun timerLabel(seconds: Long): String = stringResource(
    when (seconds) {
        3_600L -> R.string.chat_timer_hour
        86_400L -> R.string.chat_timer_day
        604_800L -> R.string.chat_timer_week
        else -> R.string.chat_timer_off
    }
)

@Composable
internal fun TimerDialog(selected: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_temporary)) },
        text = {
            Column {
                Text(stringResource(R.string.chat_temporary_text), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                TIMER_OPTIONS.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(option) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = option == selected, onClick = { onPick(option) })
                        Text(timerLabel(option))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
internal fun DeleteMessageDialog(fromMe: Boolean, myReaction: String?, onReact: (String) -> Unit, onReply: () -> Unit, onForMe: () -> Unit, onForEveryone: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_message_options)) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                EmojiPicker(myReaction, onReact)
                TextButton(onClick = onReply) { Text(stringResource(R.string.chat_reply)) }
                TextButton(onClick = onForMe) { Text(stringResource(R.string.chat_delete_for_me)) }
                if (fromMe) {
                    TextButton(onClick = onForEveryone) { Text(stringResource(R.string.chat_delete_for_everyone)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

// ======================= Seletores =======================

@Composable
internal fun PlaylistPickerDialog(
    vm: PlayerViewModel,
    onPick: (com.ordeliduarte.walksound.data.Playlist) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_share_playlist)) },
        text = {
            LazyColumn(Modifier.heightIn(max = dialogMaxHeight())) {
                items(vm.playlists.filter { it.tracks.isNotEmpty() }, key = { it.id }) { playlist ->
                    PickRow(playlist.name, songsCountText(playlist.tracks.size), null) { onPick(playlist) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
internal fun PickRow(title: String, subtitle: String, tag: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        if (tag != null) Text(tag, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            subtitle.removeSuffix(" - Topic"),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

@Composable
internal fun BackgroundDialog(
    selected: String?,
    showTheirs: Boolean,
    onShowTheirs: (Boolean) -> Unit,
    canShare: Boolean,
    onPickPhoto: (share: Boolean) -> Unit,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val current = selected?.let { chatBgFor(it) }
    var share by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_background)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextButton(onClick = { onPickPhoto(share && canShare) }) {
                    Text(stringResource(R.string.chat_wall_photo))
                }
                if (canShare) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = share, onCheckedChange = { share = it })
                        Text(stringResource(R.string.chat_wall_share), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = showTheirs, onCheckedChange = onShowTheirs)
                    Text(stringResource(R.string.chat_wall_theirs), style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                ChatBg.entries.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { bg ->
                            val shape = RoundedCornerShape(12.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(72.dp)
                                    .clip(shape)
                                    .chatBackground(bg.id, MaterialTheme.colorScheme.surfaceVariant)
                                    .then(if (bg == current) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                                    .clickable { onPick(bg.id) },
                                contentAlignment = Alignment.BottomStart
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                                    shape = RoundedCornerShape(topEnd = 8.dp),
                                ) {
                                    Text(stringResource(bg.label), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.player_close)) } }
    )
}
