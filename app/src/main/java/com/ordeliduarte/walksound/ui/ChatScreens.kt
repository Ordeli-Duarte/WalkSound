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

// ======================= Aba "Conversas" =======================

@Composable
fun ConversationsScreen(chat: ChatViewModel, vm: PlayerViewModel, onOpenChat: (ChatSummary) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        when {
            !chat.available -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.chat_unavailable),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            }
            chat.newAccessKey != null -> KeyScreen(chat)
            chat.myId == null -> SetupScreen(chat)
            else -> ChatList(chat, vm, onOpenChat)
        }
    }
}

@Composable
internal fun SetupScreen(chat: ChatViewModel) {
    var consent by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.chat_intro_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.chat_intro_text),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = { if (PrivacyPrefs.hasAccepted()) chat.createAccount() else consent = true },
            enabled = !chat.busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(if (chat.busy) R.string.chat_creating else R.string.chat_create)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { restoring = true }, enabled = !chat.busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.chat_restore))
        }
        chat.error?.let {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(it), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
    }

    if (consent) {
        ConsentDialog(
            updateWarning = false,
            cancelLabel = stringResource(R.string.cancel),
            onAccept = {
                PrivacyPrefs.accept()
                consent = false
                chat.createAccount()
            },
            onCancel = { consent = false },
            dismissible = true
        )
    }
    if (restoring) RestoreDialog(chat) { restoring = false }
}

@Composable
internal fun RestoreDialog(chat: ChatViewModel, onDismiss: () -> Unit) {
    var id by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = {
            chat.clearError()
            onDismiss()
        },
        title = { Text(stringResource(R.string.chat_restore_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = id,
                    onValueChange = { id = it.filter { c -> c.isDigit() || c == ' ' }.take(14) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.chat_restore_id)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it.take(30) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.chat_restore_key)) }
                )
                chat.error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { chat.restore(id, key) { onDismiss() } }, enabled = !chat.busy) {
                if (chat.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.chat_restore_action))
            }
        },
        dismissButton = {
            TextButton(onClick = {
                chat.clearError()
                onDismiss()
            }) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/** Mostra a chave de acesso uma única vez. */
@Composable
internal fun KeyScreen(chat: ChatViewModel) {
    val accessKey = chat.newAccessKey ?: return
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copied = stringResource(R.string.chat_copied)
    var saved by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)
    ) {
        Text(stringResource(R.string.chat_key_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.chat_key_text), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))

        chat.myId?.let { id ->
            Text(stringResource(R.string.chat_my_id), style = MaterialTheme.typography.labelMedium)
            Text(Crypto.formatId(id), style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(16.dp))
        }

        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Text(
                accessKey,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(20.dp)
            )
        }
        TextButton(onClick = {
            clipboard.setText(AnnotatedString(accessKey))
            Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
        }) {
            Icon(Icons.Default.ContentCopy, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.chat_copy))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = saved, onCheckedChange = { saved = it })
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.chat_key_saved))
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = chat::keySaved, enabled = saved, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.chat_continue))
        }
    }
}

@Composable
internal fun ChatList(chat: ChatViewModel, vm: PlayerViewModel, onOpenChat: (ChatSummary) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val copied = stringResource(R.string.chat_copied)
    val myId = chat.myId.orEmpty()
    var adding by remember { mutableStateOf(false) }
    var showGroups by remember { mutableStateOf(false) }
    if (showGroups) GroupsScreen(chat, vm) { showGroups = false }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            var background by remember { mutableStateOf(ChatKeepAliveService.isEnabled(context)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showGroups = true }) { Text(stringResource(R.string.group_title)) }
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.keep_title), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = background,
                    onCheckedChange = {
                        background = it
                        ChatKeepAliveService.setEnabled(context, it)
                    }
                )
            }
            if (background) {
                TextButton(
                    onClick = { ChatKeepAliveService.openNotificationSettings(context) },
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) { Text(stringResource(R.string.keep_hide)) }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.chat_my_id), style = MaterialTheme.typography.labelMedium)
                        Text(Crypto.formatId(myId), style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
                    }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(myId))
                        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.chat_copy)) }
                    IconButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "WalkSound ID: " + Crypto.formatId(myId))
                        context.startActivity(Intent.createChooser(send, null))
                    }) { Icon(Icons.Default.Share, contentDescription = stringResource(R.string.chat_share)) }
                    IconButton(onClick = { adding = true }) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.chat_new))
                    }
                }
            }
        }

        if (chat.chats.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.chat_empty),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )
            }
        }

        items(chat.chats, key = { it.chatId }) { item ->
            val name = chat.displayName(item.otherId)
            Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenChat(item) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PeerAvatar(chat, item.otherId, 48.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val note = when {
                        item.isPending && item.requester != myId -> stringResource(R.string.chat_request_text, name)
                        item.isPending -> stringResource(R.string.chat_pending)
                        else -> ""
                    }
                    if (note.isNotEmpty()) {
                        Text(
                            note,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else if (!item.isPending) {
                        // Como no Instagram: quando o amigo foi visto pela última vez
                        val activeAt = chat.lastActiveOf(item.chatId)
                        if (activeAt > 0L) {
                            Text(
                                seenAgoText(activeAt),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
                val count = chat.unread[item.chatId] ?: 0
                if (count > 0) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (count > 99) "99+" else "$count",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            // Linha fininha na cor de destaque separando as conversas
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
            }
        }
    }

    if (adding) {
        var idText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                chat.clearError()
                adding = false
            },
            title = { Text(stringResource(R.string.chat_new)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = idText,
                        onValueChange = { idText = it.filter { c -> c.isDigit() || c == ' ' }.take(14) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.chat_new_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    chat.error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        chat.startChat(idText) { summary ->
                            adding = false
                            onOpenChat(summary)
                        }
                    },
                    enabled = !chat.busy
                ) {
                    if (chat.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.chat_start))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    chat.clearError()
                    adding = false
                }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
