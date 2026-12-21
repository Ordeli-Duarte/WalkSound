package com.ordeliduarte.walksound.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.chat.ChatNotifySettings
import com.ordeliduarte.walksound.chat.ChatViewModel
import com.ordeliduarte.walksound.chat.Content
import com.ordeliduarte.walksound.chat.Crypto
import com.ordeliduarte.walksound.chat.UiMessage

private val linkPattern = Regex("(https?://|www\\.)\\S+")

/** Perfil do contato, com notificações e tudo o que foi enviado. */
@Composable
fun ProfileScreen(
    chat: ChatViewModel,
    chatId: String,
    otherId: String,
    onSave: (UiMessage) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val unset = stringResource(R.string.chat_profile_unset)
    var tab by remember { mutableStateOf(0) }
    var muted by remember { mutableStateOf(ChatNotifySettings.isMuted(context, chatId)) }
    var vibrate by remember { mutableStateOf(ChatNotifySettings.vibrates(context, chatId)) }
    var confirmClear by remember { mutableStateOf(false) }

    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            ChatNotifySettings.setSound(context, chatId, uri)
        }
    }

    val files = chat.messages.filter { it.content is Content.FilePart && it.file != null }
    val media = files.filter { (it.content as Content.FilePart).mime.startsWith("image/") }.reversed()
    val documents = files.filter { !(it.content as Content.FilePart).mime.startsWith("image/") }.reversed()
    val urls = chat.messages.mapNotNull { (it.content as? Content.Text)?.text }
        .flatMap { text -> linkPattern.findAll(text).map { it.value }.toList() }
        .reversed()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.Start)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                        PeerAvatar(chat, otherId, 160.dp)
                        Spacer(Modifier.height(16.dp))
                        Text(stringResource(R.string.chat_nickname) + ": " + (chat.nicknames[otherId] ?: unset))
                        Text(stringResource(R.string.chat_profile_name, chat.peerNames[otherId] ?: unset))
                        Text("ID: " + Crypto.formatId(otherId), fontFamily = FontFamily.Monospace)
                    }
                }
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text(stringResource(R.string.notif_title), style = MaterialTheme.typography.titleMedium)
                        SwitchRow(stringResource(R.string.notif_mute), muted) {
                            muted = it
                            ChatNotifySettings.setMuted(context, chatId, it)
                        }
                        SwitchRow(stringResource(R.string.notif_vibrate), vibrate) {
                            vibrate = it
                            ChatNotifySettings.setVibrates(context, chatId, it)
                        }
                        TextButton(onClick = {
                            soundPicker.launch(
                                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, ChatNotifySettings.sound(context, chatId))
                            )
                        }) { Text(stringResource(R.string.notif_sound)) }
                        TextButton(onClick = { confirmClear = true }) {
                            Text(stringResource(R.string.chat_clear), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                item {
                    TabRow(selectedTabIndex = tab) {
                        listOf(R.string.tab_media, R.string.tab_links, R.string.tab_docs).forEachIndexed { index, label ->
                            Tab(selected = tab == index, onClick = { tab = index }, text = { Text(stringResource(label)) })
                        }
                    }
                }
                val empty = when (tab) {
                    0 -> media.isEmpty()
                    1 -> urls.isEmpty()
                    else -> documents.isEmpty()
                }
                if (empty) {
                    item { Text(stringResource(R.string.tab_empty), modifier = Modifier.padding(16.dp)) }
                }
                when (tab) {
                    0 -> items(media.chunked(3)) { row ->
                        Row(Modifier.fillMaxWidth().padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            row.forEach { message ->
                                AsyncImage(
                                    model = message.file,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).aspectRatio(1f).clickable { onSave(message) }
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    1 -> items(urls) { url ->
                        Text(
                            url,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clickable {
                                try {
                                    links.openUri(if (url.startsWith("www.")) "https://$url" else url)
                                } catch (e: Exception) {
                                    // nenhum app para abrir o link
                                }
                            }.padding(16.dp)
                        )
                    }
                    else -> items(documents) { message ->
                        Text(
                            "📄 " + (message.content as Content.FilePart).name,
                            modifier = Modifier.fillMaxWidth().clickable { onSave(message) }.padding(16.dp)
                        )
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.chat_clear)) },
            text = { Text(stringResource(R.string.chat_clear_text)) },
            confirmButton = {
                TextButton(onClick = {
                    chat.clearHistory()
                    confirmClear = false
                }) { Text(stringResource(R.string.chat_clear)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
