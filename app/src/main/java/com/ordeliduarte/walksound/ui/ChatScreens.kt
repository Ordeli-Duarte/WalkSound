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
private fun SetupScreen(chat: ChatViewModel) {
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
private fun RestoreDialog(chat: ChatViewModel, onDismiss: () -> Unit) {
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
private fun KeyScreen(chat: ChatViewModel) {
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
private fun ChatList(chat: ChatViewModel, vm: PlayerViewModel, onOpenChat: (ChatSummary) -> Unit) {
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
                val read = chat.friendRead
                if (read != null && message.id == chat.messages.lastOrNull { it.fromMe && it.tsMs <= read.first }?.id) {
                    SeenLabel(read.second)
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

// ======================= Mensagens =======================

@Composable
private fun MessageItem(message: UiMessage, vm: PlayerViewModel, onLongPress: () -> Unit) {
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
        is Content.Profile, is Content.Wallpaper, is Content.Read, is Content.Delete, is Content.Reaction, is Content.FilePart -> Unit
        is Content.Timer -> SystemLine(
            if (content.seconds > 0) stringResource(R.string.chat_temporary_on, timerLabel(content.seconds))
            else stringResource(R.string.chat_temporary_off)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(message: UiMessage, onLongPress: () -> Unit, content: @Composable () -> Unit) {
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
                if (message.temporary) {
                    Icon(
                        Icons.Default.Schedule,
                        contentDescription = stringResource(R.string.chat_temporary),
                        modifier = Modifier.align(Alignment.End).size(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SystemLine(text: String) {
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
private fun SongCard(track: Track, vm: PlayerViewModel) {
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
private fun PlaylistCard(share: Content.PlaylistShare, vm: PlayerViewModel) {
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

// ======================= Apagar e mensagens temporárias =======================

private val TIMER_OPTIONS = listOf(0L, 3_600L, 86_400L, 604_800L)

@Composable
private fun timerLabel(seconds: Long): String = stringResource(
    when (seconds) {
        3_600L -> R.string.chat_timer_hour
        86_400L -> R.string.chat_timer_day
        604_800L -> R.string.chat_timer_week
        else -> R.string.chat_timer_off
    }
)

@Composable
private fun TimerDialog(selected: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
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
private fun DeleteMessageDialog(fromMe: Boolean, myReaction: String?, onReact: (String) -> Unit, onReply: () -> Unit, onForMe: () -> Unit, onForEveryone: () -> Unit, onDismiss: () -> Unit) {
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
private fun PlaylistPickerDialog(
    vm: PlayerViewModel,
    onPick: (com.ordeliduarte.walksound.data.Playlist) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_share_playlist)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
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
private fun PickRow(title: String, subtitle: String, tag: String?, onClick: () -> Unit) {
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
private fun BackgroundDialog(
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

// ======================= Fotos e perfil =======================

@Composable
private fun LocalPhoto(file: File, version: Int, modifier: Modifier) {
    val context = LocalContext.current
    val request = remember(file.path, version) {
        ImageRequest.Builder(context)
            .data(file)
            .memoryCacheKey("${file.name}_${version}_${file.lastModified()}")
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
    }
    AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}

@Composable
fun PeerAvatar(chat: ChatViewModel, otherId: String, size: Dp, modifier: Modifier = Modifier) {
    val file = chat.peerPhotoFile(otherId)
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (file != null) LocalPhoto(file, chat.mediaVersion, Modifier.fillMaxSize())
        else Icon(Icons.Default.Person, contentDescription = null)
    }
}

/** Imagem aparece na conversa; qualquer arquivo pode ser salvo no celular. */
@Composable
private fun FileCard(chat: ChatViewModel, vm: PlayerViewModel, message: UiMessage, part: Content.FilePart, onSave: () -> Unit) {
    val file = message.file
    if (file != null && part.mime.startsWith("audio/")) {
        // Mensagem de voz: toca aqui mesmo (a música do app pausa)
        VoiceBubble(file) { if (vm.isPlaying) vm.togglePlay() }
        return
    }
    if (file != null && part.mime.startsWith("image/")) {
        AsyncImage(
            model = file,
            contentDescription = part.name,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.widthIn(max = 260.dp).heightIn(max = 320.dp)
        )
    } else {
        Text("📎 " + part.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    if (file != null) {
        TextButton(onClick = onSave) { Text(stringResource(R.string.order_save)) }
    } else {
        val (received, total) = chat.fileProgress(message.id)
        Text("$received / $total", style = MaterialTheme.typography.bodySmall)
    }
}

private fun searchText(content: Content?): String = when (content) {
    is Content.Text -> content.text
    is Content.Song -> content.track.title + " " + content.track.artist
    is Content.PlaylistShare -> content.name
    is Content.FilePart -> content.name
    else -> ""
}

@Composable
private fun SeenLabel(at: Long) {
    val now by produceState(System.currentTimeMillis(), at) {
        while (true) {
            value = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val minutes = ((now - at) / 60_000).coerceAtLeast(0).toInt()
    Text(
        when {
            minutes < 1 -> stringResource(R.string.seen_now)
            minutes < 60 -> stringResource(R.string.seen_minutes, minutes)
            else -> stringResource(R.string.seen_hours, minutes / 60)
        },
        style = MaterialTheme.typography.labelSmall,
        textAlign = TextAlign.End,
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
    )
}

/** Foto na conversa, sem moldura. Toque abre em tela cheia; segurar mostra as opções. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PictureMessage(message: UiMessage, file: File, onOpen: () -> Unit, onLongPress: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.fromMe) Arrangement.End else Arrangement.Start) {
        AsyncImage(
            model = file,
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .widthIn(max = 280.dp)
                .heightIn(max = 360.dp)
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
        )
    }
}

@Composable
private fun PictureViewer(
    file: File?,
    onClose: () -> Unit,
    onSave: () -> Unit,
    onReply: () -> Unit,
    onForward: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(model = file, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Row(Modifier.fillMaxWidth().statusBarsPadding(), horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), tint = Color.White)
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.chat_message_options), tint = Color.White)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.order_save)) }, onClick = { menu = false; onSave() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.chat_reply)) }, onClick = { menu = false; onReply() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.chat_forward)) }, onClick = { menu = false; onForward() })
                    }
                }
            }
        }
    }
}

@Composable
private fun ForwardDialog(chat: ChatViewModel, onDismiss: () -> Unit, onPick: (ChatSummary) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_forward)) },
        text = {
            LazyColumn {
                items(chat.chats.filter { !it.isPending }, key = { it.chatId }) { contact ->
                    Text(
                        chat.displayName(contact.otherId),
                        modifier = Modifier.fillMaxWidth().clickable { onPick(contact) }.padding(vertical = 12.dp)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Texto curto da mensagem que está sendo respondida. */
private fun replyPreview(content: Content?): String = when (content) {
    is Content.Text -> content.text
    is Content.Song -> "♪ " + content.track.title
    is Content.PlaylistShare -> content.name
    is Content.FilePart -> content.name
    else -> "…"
}.take(120)

/**
 * Arrastar a mensagem para o centro da conversa responde a ela: as da outra pessoa vão para a
 * direita e as minhas para a esquerda. Ao soltar, a mensagem volta ao lugar.
 */
@Composable
private fun SwipeToReply(enabled: Boolean, fromMe: Boolean, onReply: () -> Unit, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val limit = with(LocalDensity.current) { 64.dp.toPx() }
    var offset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var triggered by remember { mutableStateOf(false) }
    val shown by animateFloatAsState(
        targetValue = offset,
        animationSpec = if (dragging) snap() else spring(),
        label = "swipe"
    )
    val haptic = LocalHapticFeedback.current
    val onReplyNow by rememberUpdatedState(onReply)

    Box(
        Modifier
            .fillMaxWidth()
            .pointerInput(fromMe) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        triggered = false
                    },
                    onDragEnd = {
                        dragging = false
                        if (triggered) onReplyNow()
                        offset = 0f
                    },
                    onDragCancel = {
                        dragging = false
                        offset = 0f
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        offset = if (fromMe) (offset + amount).coerceIn(-limit * 1.3f, 0f)
                        else (offset + amount).coerceIn(0f, limit * 1.3f)
                        val reached = abs(offset) >= limit
                        if (reached && !triggered) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        triggered = reached
                    }
                )
            }
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Reply,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(if (fromMe) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 16.dp)
                .alpha((abs(shown) / limit).coerceIn(0f, 1f))
        )
        Box(Modifier.offset { IntOffset(shown.roundToInt(), 0) }) { content() }
    }
}

private val QUICK_EMOJIS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")
private val MORE_EMOJIS = listOf(
    "🔥", "👏", "🎉", "😍", "🥰", "😎", "🤔", "😅", "😭", "😡", "🤯", "🥹",
    "💯", "👀", "🙌", "🎶", "🎧", "✨", "💔", "😴", "🤝", "👎", "😘", "🤗"
)

/** Emojis rápidos como no WhatsApp; o "+" abre mais opções. Tocar no seu emoji tira a reação. */
@Composable
private fun EmojiPicker(selected: String?, onPick: (String) -> Unit) {
    var more by remember { mutableStateOf(false) }
    @Composable
    fun Emoji(emoji: String) {
        Text(
            emoji,
            fontSize = 26.sp,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (emoji == selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .clickable { onPick(emoji) }
                .padding(6.dp)
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        QUICK_EMOJIS.forEach { Emoji(it) }
        Text(
            if (more) "−" else "+",
            fontSize = 24.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clip(CircleShape).clickable { more = !more }.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
    if (more) {
        MORE_EMOJIS.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { row.forEach { Emoji(it) } }
        }
    }
}

/** As reações aparecem coladas embaixo da mensagem, com o número quando há mais de uma pessoa. */
@Composable
private fun ReactionChips(message: UiMessage, me: String, onTap: (String) -> Unit) {
    val counts = message.reactions.values.groupingBy { it }.eachCount()
    val mine = message.reactions[me]
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = if (message.fromMe) Arrangement.End else Arrangement.Start
    ) {
        counts.forEach { (emoji, count) ->
            Surface(
                onClick = { onTap(emoji) },
                shape = RoundedCornerShape(12.dp),
                color = if (emoji == mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.padding(end = 4.dp)
            ) {
                Text(
                    if (count > 1) "$emoji $count" else emoji,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}
