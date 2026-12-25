package com.ordeliduarte.walksound.ui

import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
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

// ======================= Fotos e perfil =======================

@Composable
internal fun LocalPhoto(file: File, version: Int, modifier: Modifier) {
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
internal fun FileCard(chat: ChatViewModel, vm: PlayerViewModel, message: UiMessage, part: Content.FilePart, onSave: () -> Unit) {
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

internal fun searchText(content: Content?): String = when (content) {
    is Content.Text -> content.text
    is Content.Song -> content.track.title + " " + content.track.artist
    is Content.PlaylistShare -> content.name
    is Content.FilePart -> content.name
    else -> ""
}

/** "Visto há 1 dia e 3 h": passa de horas para dias depois de 24 h e se atualiza sozinho. */
@Composable
internal fun seenAgoText(at: Long): String {
    val now by produceState(System.currentTimeMillis(), at) {
        while (true) {
            value = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val minutes = ((now - at) / 60_000).coerceAtLeast(0).toInt()
    return when {
        minutes < 1 -> stringResource(R.string.seen_now)
        minutes < 60 -> stringResource(R.string.seen_minutes, minutes)
        minutes < 24 * 60 -> stringResource(R.string.seen_hours, minutes / 60)
        else -> {
            val days = minutes / (24 * 60)
            val hours = (minutes / 60) % 24
            if (hours == 0) resources.getQuantityString(R.plurals.seen_days, days, days)
            else resources.getQuantityString(R.plurals.seen_days_hours, days, days, hours)
        }
    }
}

/** Foto na conversa, sem moldura. Toque abre em tela cheia; segurar mostra as opções. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PictureMessage(message: UiMessage, file: File, onOpen: () -> Unit, onLongPress: () -> Unit) {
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
internal fun PictureViewer(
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
internal fun ForwardDialog(chat: ChatViewModel, onDismiss: () -> Unit, onPick: (ChatSummary) -> Unit) {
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
internal fun replyPreview(content: Content?): String = when (content) {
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
internal fun SwipeToReply(enabled: Boolean, fromMe: Boolean, onReply: () -> Unit, content: @Composable () -> Unit) {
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

internal val QUICK_EMOJIS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")
internal val MORE_EMOJIS = listOf(
    "🔥", "👏", "🎉", "😍", "🥰", "😎", "🤔", "😅", "😭", "😡", "🤯", "🥹",
    "💯", "👀", "🙌", "🎶", "🎧", "✨", "💔", "😴", "🤝", "👎", "😘", "🤗"
)

/** Emojis rápidos como no WhatsApp; o "+" abre mais opções. Tocar no seu emoji tira a reação. */
@Composable
internal fun EmojiPicker(selected: String?, onPick: (String) -> Unit) {
    var typing by remember { mutableStateOf(false) }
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
            "+",
            fontSize = 24.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clip(CircleShape).clickable { typing = true }.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
    if (typing) {
        AnyEmojiDialog(onPick = { typing = false; onPick(it) }, onDismiss = { typing = false })
    }
}

/** Abre o teclado: o primeiro emoji digitado vira a reação. Embaixo, mais alguns atalhos. */
@Composable
private fun AnyEmojiDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.emoji_any_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { value ->
                        val first = firstEmoji(value)
                        if (first != null) onPick(first) else text = ""
                    },
                    placeholder = { Text(stringResource(R.string.emoji_any_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
                Spacer(Modifier.height(8.dp))
                MORE_EMOJIS.chunked(6).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { emoji ->
                            Text(
                                emoji,
                                fontSize = 26.sp,
                                modifier = Modifier.clip(CircleShape).clickable { onPick(emoji) }.padding(6.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** O primeiro emoji (com tom de pele, bandeira etc.) do texto, ou null se não houver. */
private fun firstEmoji(text: String): String? {
    if (text.isEmpty()) return null
    val breaker = java.text.BreakIterator.getCharacterInstance()
    breaker.setText(text)
    val end = breaker.next()
    if (end == java.text.BreakIterator.DONE || end <= 0) return null
    val cluster = text.substring(0, end)
    val type = Character.getType(cluster.codePointAt(0))
    return if (type == Character.OTHER_SYMBOL.toInt()) cluster else null
}

/** As reações aparecem coladas embaixo da mensagem, com o número quando há mais de uma pessoa. */
@Composable
internal fun ReactionChips(message: UiMessage, me: String, onTap: (String) -> Unit) {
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
