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

// ======================= Uma conversa =======================

@Composable
fun ChatScreen(chat: ChatViewModel, vm: PlayerViewModel, summary: ChatSummary, onBack: () -> Unit) {
    DisposableEffect(summary.chatId) {
        chat.openConversation(summary)
        onDispose { chat.closeConversation() }
    }

    val current = chat.current ?: summary
    val me = chat.myId.orEmpty()
    val name = chat.displayName(current.otherId)
    val incomingRequest = current.isPending && current.requester != me
    val waiting = current.isPending && current.requester == me

    var menu by remember { mutableStateOf(false) }
    var nicknameDialog by remember { mutableStateOf(false) }
    var securityDialog by remember { mutableStateOf(false) }
    var backgroundDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    var attachMenu by remember { mutableStateOf(false) }
    var songPicker by remember { mutableStateOf(false) }
    var playlistPicker by remember { mutableStateOf(false) }
    var collabDialog by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var timerDialog by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<UiMessage?>(null) }
    var profileDialog by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<String?>(null) }
    val context0 = LocalContext.current
    val voice = remember { VoiceRecorder(context0) }
    var recording by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (voice.active) voice.cancel() } }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && voice.start()) recording = true
    }
    var saving by remember { mutableStateOf<File?>(null) }
    var viewing by remember { mutableStateOf<UiMessage?>(null) }
    var forwarding by remember { mutableStateOf<UiMessage?>(null) }
    val context = LocalContext.current
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) chat.sendFile(uri)
    }
    val fileSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val source = saving
        if (uri != null && source != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out -> source.inputStream().use { it.copyTo(out) } }
            } catch (e: Exception) {
                Toast.makeText(context, R.string.chat_error, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val save: (UiMessage) -> Unit = { message ->
        val part = message.content as? Content.FilePart
        if (part != null && message.file != null) {
            saving = message.file
            fileSaver.launch(part.name.replace('/', '_'))
        }
    }
    val shownMessages = if (!searching || search.isBlank()) chat.messages
    else chat.messages.filter { searchText(it.content).contains(search.trim(), ignoreCase = true) }
    var sharePhoto by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) chat.setWallpaperPhoto(uri, sharePhoto)
    }

    val wallpaper = chat.wallpaperFile(current.chatId)
    Box(Modifier.fillMaxSize()) {
    if (wallpaper != null) {
        LocalPhoto(wallpaper, chat.mediaVersion, Modifier.matchParentSize())
        // Escurece um pouco para as mensagens continuarem legíveis
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.2f)))
    }
    Column(
        Modifier
            .fillMaxSize()
            .then(
                if (wallpaper == null) Modifier.chatBackground(chat.backgrounds[current.chatId], MaterialTheme.colorScheme.background)
                else Modifier
            )
            .imePadding()
    ) {
        // Barra de cima
        Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                PeerAvatar(chat, current.otherId, 36.dp, Modifier.clickable { profileDialog = true })
                Spacer(Modifier.width(10.dp))
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).clickable { profileDialog = true }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { searching = !searching; search = "" }) {
                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.chat_search))
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu_more))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.chat_nickname)) }, onClick = { menu = false; nicknameDialog = true })
                        DropdownMenuItem(text = { Text(stringResource(R.string.chat_security)) }, onClick = { menu = false; securityDialog = true; chat.loadSafetyCode() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.chat_background)) }, onClick = { menu = false; backgroundDialog = true })
                        if (!current.isPending) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.chat_temporary)) }, onClick = { menu = false; timerDialog = true })
                        }
                        DropdownMenuItem(text = { Text(stringResource(R.string.chat_delete)) }, onClick = { menu = false; deleteDialog = true })
                    }
                }
            }
        }

        if (searching) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.chat_search)) },
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(8.dp)
            )
        }

        // Mensagens
        val listState = rememberLazyListState()
        LaunchedEffect(chat.messages.lastOrNull()?.id) {
            if (chat.messages.isNotEmpty() && !searching) listState.scrollToItem(chat.messages.lastIndex)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(shownMessages, key = { it.id }) { message ->
                val content = message.content
                val picture = message.file
                SwipeToReply(
                    enabled = content is Content.Text || content is Content.Song ||
                        content is Content.PlaylistShare || content is Content.FilePart,
                    fromMe = message.fromMe,
                    onReply = { replyTo = replyPreview(content) }
                ) {
                if (content is Content.FilePart && picture != null && content.mime.startsWith("image/")) {
                    PictureMessage(message, picture, onOpen = { viewing = message }) { selected = message }
                    val pictureStatus = if (message.fromMe) message.status else null
                    if (pictureStatus != null) {
                        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.End) {
                            StatusTicks(pictureStatus)
                        }
                    }
                } else if (content is Content.FilePart) {
                    Bubble(message, { selected = message }) {
                        FileCard(chat, vm, message, content) { save(message) }
                    }
                } else {
                    MessageItem(message, vm, onLongPress = { selected = message })
                }
                }
                if (message.reactions.isNotEmpty()) {
                    ReactionChips(message, chat.myId.orEmpty()) { chat.react(message, it) }
                }
            }
        }

        chat.error?.let {
            Text(
                stringResource(it),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                    .clickable { chat.clearError() }
                    .padding(8.dp)
            )
        }

        if (chat.sendingFile) {
            Text(
                stringResource(R.string.chat_sending_file),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(8.dp)
            )
        }
        replyTo?.let {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("↩ $it", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton(onClick = { replyTo = null }) { Text(stringResource(R.string.cancel)) }
            }
        }

        when {
            incomingRequest -> Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.chat_request_text, name), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = chat::accept) { Text(stringResource(R.string.chat_accept)) }
                        OutlinedButton(onClick = {
                            chat.declineAndBlock()
                            onBack()
                        }) { Text(stringResource(R.string.chat_decline)) }
                    }
                }
            }
            waiting -> Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.chat_pending), modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
            else -> Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.Bottom) {
                    if (!recording) Box {
                        IconButton(onClick = { attachMenu = true }) {
                            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.chat_attach))
                        }
                        DropdownMenu(expanded = attachMenu, onDismissRequest = { attachMenu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.chat_send_file)) }, onClick = { attachMenu = false; filePicker.launch(arrayOf("*/*")) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.chat_share_song)) }, onClick = { attachMenu = false; songPicker = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.chat_share_playlist)) }, onClick = { attachMenu = false; playlistPicker = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.chat_collab)) }, onClick = { attachMenu = false; collabDialog = true })
                        }
                    }
                    if (recording) {
                        RecordingBar(
                            voice,
                            modifier = Modifier.weight(1f),
                            onCancel = { recording = false },
                            onSend = { file ->
                                recording = false
                                val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
                                chat.forwardFile(current, file, "voz-$stamp.m4a", "audio/mp4")
                            }
                        )
                    } else OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(2000) },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.chat_message_hint)) },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp)
                    )
                    if (!recording && text.isBlank()) {
                        // Sem texto, o botão de enviar vira o microfone
                        IconButton(onClick = {
                            if (ContextCompat.checkSelfPermission(context0, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                if (voice.start()) recording = true
                            } else {
                                micPermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }) { Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.voice_record)) }
                    } else if (!recording) {
                        IconButton(
                            onClick = {
                                chat.sendText(text, replyTo.orEmpty())
                                replyTo = null
                                text = ""
                            }
                        ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.chat_send)) }
                    }
                }
            }
        }
    }

    }

    // ---------- Diálogos ----------
    val forward = forwarding
    if (forward != null) {
        ForwardDialog(chat, onDismiss = { forwarding = null }) { contact ->
            val part = forward.content as? Content.FilePart
            val file = forward.file
            if (part != null && file != null) chat.forwardFile(contact, file, part.name, part.mime)
            forwarding = null
        }
    }
    if (profileDialog) {
        ProfileScreen(
            chat, current.chatId, current.otherId,
            onSave = { item ->
                // Foto abre em tela cheia; documento é salvo direto
                if ((item.content as? Content.FilePart)?.mime?.startsWith("image/") == true) viewing = item else save(item)
            }
        ) { profileDialog = false }
    }
    viewing?.let { item ->
        PictureViewer(
            file = item.file,
            onClose = { viewing = null },
            onSave = { save(item) },
            onReply = {
                replyTo = (item.content as? Content.FilePart)?.name
                viewing = null
                profileDialog = false
            },
            onForward = {
                forwarding = item
                viewing = null
                profileDialog = false
            }
        )
    }
    selected?.let { message ->
        DeleteMessageDialog(
            fromMe = message.fromMe,
            myReaction = chat.myId?.let { message.reactions[it] },
            onReact = { emoji ->
                chat.react(message, emoji)
                selected = null
            },
            onReply = {
                replyTo = replyPreview(message.content)
                selected = null
            },
            onForMe = {
                chat.deleteForMe(message.id)
                selected = null
            },
            onForEveryone = {
                chat.deleteForEveryone(message)
                selected = null
            },
            onDismiss = { selected = null }
        )
    }
    if (timerDialog) {
        TimerDialog(
            selected = chat.timerOf(current.chatId),
            onPick = {
                chat.setTimer(it)
                timerDialog = false
            },
            onDismiss = { timerDialog = false }
        )
    }
    if (nicknameDialog) {
        NameDialog(
            title = stringResource(R.string.chat_nickname),
            confirmLabel = stringResource(R.string.save),
            initial = chat.nicknames[current.otherId].orEmpty(),
            onConfirm = {
                chat.setNickname(current.otherId, it)
                nicknameDialog = false
            },
            onDismiss = { nicknameDialog = false },
            hint = stringResource(R.string.chat_nickname_hint)
        )
    }
    if (collabDialog) {
        NameDialog(
            title = stringResource(R.string.chat_collab),
            confirmLabel = stringResource(R.string.playlist_create),
            initial = "",
            onConfirm = {
                chat.createCollab(it)
                collabDialog = false
            },
            onDismiss = { collabDialog = false },
            hint = stringResource(R.string.chat_collab_name)
        )
    }
    if (securityDialog) {
        AlertDialog(
            onDismissRequest = {
                securityDialog = false
                chat.clearSafetyCode()
            },
            title = { Text(stringResource(R.string.chat_security_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.chat_security_text), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(16.dp))
                    val code = chat.safetyCode
                    if (code == null) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    else Text(code, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    securityDialog = false
                    chat.clearSafetyCode()
                }) { Text(stringResource(R.string.player_close)) }
            }
        )
    }
    if (backgroundDialog) {
        BackgroundDialog(
            selected = if (wallpaper == null) chat.backgrounds[current.chatId] else null,
            showTheirs = chat.showsTheirWallpaper(current.chatId),
            onShowTheirs = { chat.setShowTheirWallpaper(current.chatId, it) },
            canShare = !current.isPending,
            onPickPhoto = { share ->
                sharePhoto = share
                backgroundDialog = false
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onPick = {
                chat.setBackground(it)
                backgroundDialog = false
            },
            onDismiss = { backgroundDialog = false }
        )
    }
    if (deleteDialog) {
        AlertDialog(
            onDismissRequest = { deleteDialog = false },
            title = { Text(stringResource(R.string.chat_delete)) },
            text = { Text(stringResource(R.string.chat_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    deleteDialog = false
                    chat.deleteConversation()
                    onBack()
                }) { Text(stringResource(R.string.chat_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleteDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    if (songPicker) {
        SongPickerScreen(vm, onPick = {
            chat.shareSong(it)
            songPicker = false
        }, onDismiss = { songPicker = false })
    }
    if (playlistPicker) {
        PlaylistPickerDialog(vm, onPick = {
            chat.sharePlaylist(it)
            playlistPicker = false
        }, onDismiss = { playlistPicker = false })
    }
}
