package com.ordeliduarte.walksound.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.chat.ChatRepository
import com.ordeliduarte.walksound.chat.ChatViewModel
import com.ordeliduarte.walksound.chat.Content
import com.ordeliduarte.walksound.chat.Group
import com.ordeliduarte.walksound.chat.GroupMessage
import com.ordeliduarte.walksound.chat.GroupRepository
import com.ordeliduarte.walksound.player.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Grupos, no estilo do Discord: lista de grupos, canais com tópicos e a conversa. */
@Composable
fun GroupsScreen(chat: ChatViewModel, vm: PlayerViewModel, onDismiss: () -> Unit) {
    var groups by remember { mutableStateOf<List<Group>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    var groupId by remember { mutableStateOf<String?>(null) }
    var channelId by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var uid by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            uid = ChatRepository.ensureSession()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            failed = true
        }
    }
    DisposableEffect(uid) {
        val listener = uid?.let { id ->
            GroupRepository.listen(id, onError = { failed = true }) {
                groups = it
                failed = false
            }
        }
        onDispose { listener?.remove() }
    }

    val group = groups.firstOrNull { it.id == groupId }
    val channel = group?.channels?.firstOrNull { it.id == channelId }

    fun back() {
        when {
            channel != null -> channelId = null
            group != null -> groupId = null
            else -> onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { back() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BackHandler { back() }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
                when {
                    group != null && channel != null ->
                        ChannelPage(chat, vm, group, channel.id, channel.name) { back() }
                    group != null -> ChannelList(chat, group, onBack = { back() }, onOpen = { channelId = it })
                    else -> {
                        TopBar(stringResource(R.string.group_title), { back() }) {
                            IconButton(onClick = { creating = true }) {
                                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.group_new))
                            }
                        }
                        if (failed) Text(stringResource(R.string.group_error), modifier = Modifier.padding(16.dp))
                        else if (groups.isEmpty()) Text(stringResource(R.string.group_empty), modifier = Modifier.padding(16.dp))
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(groups, key = { it.id }) { item ->
                                Text(
                                    item.name,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.fillMaxWidth().clickable { groupId = item.id }.padding(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) NewGroupDialog(chat) { creating = false }
}

@Composable
private fun TopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Faz a ação no servidor e avisa se falhar. */
@Composable
private fun rememberAction(): (suspend () -> Unit) -> Unit {
    val scope: CoroutineScope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    return { block ->
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Toast.makeText(context, R.string.chat_error, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
private fun NewGroupDialog(chat: ChatViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    val action = rememberAction()
    val contacts = chat.chats.filter { !it.isPending }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.group_new)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.group_name)) }
                )
                LazyColumn {
                    items(contacts, key = { it.otherId }) { contact ->
                        val toggle = {
                            chosen = if (contact.otherId in chosen) chosen - contact.otherId else chosen + contact.otherId
                        }
                        Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = contact.otherId in chosen, onCheckedChange = { toggle() })
                            Text(chat.displayName(contact.otherId))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && !busy,
                onClick = {
                    busy = true
                    action {
                        try {
                            GroupRepository.create(name.trim(), chosen.toList())
                            onDismiss()
                        } finally {
                            busy = false
                        }
                    }
                }
            ) { Text(stringResource(R.string.group_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun ChannelList(chat: ChatViewModel, group: Group, onBack: () -> Unit, onOpen: (String) -> Unit) {
    // "" = novo canal; id de um canal = novo tópico nele
    var newIn by remember { mutableStateOf<String?>(null) }
    var members by remember { mutableStateOf(false) }

    TopBar(group.name, onBack) {
        IconButton(onClick = { members = true }) {
            Icon(Icons.Default.Person, contentDescription = stringResource(R.string.group_members))
        }
        IconButton(onClick = { newIn = "" }) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.group_new_channel))
        }
    }
    val top = group.channels.filter { it.parent.isEmpty() }
    LazyColumn(Modifier.fillMaxSize()) {
        top.forEach { channel ->
            item(key = channel.id) {
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(channel.id) }.padding(start = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("# " + channel.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { newIn = channel.id }) { Text(stringResource(R.string.group_new_topic)) }
                }
            }
            items(group.channels.filter { it.parent == channel.id }, key = { it.id }) { topic ->
                Text(
                    "↳ " + topic.name,
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(topic.id) }.padding(start = 40.dp, top = 10.dp, bottom = 10.dp)
                )
            }
        }
    }

    newIn?.let { parent ->
        NameDialog(
            stringResource(if (parent.isEmpty()) R.string.group_new_channel else R.string.group_new_topic),
            onDismiss = { newIn = null }
        ) { name -> GroupRepository.addChannel(group.id, name, parent) }
    }
    if (members) MembersDialog(chat, group, onLeft = onBack) { members = false }
}

@Composable
private fun NameDialog(title: String, onDismiss: () -> Unit, onConfirm: suspend (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    val action = rememberAction()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true) },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val value = name.trim()
                    name = ""
                    action {
                        onConfirm(value)
                        onDismiss()
                    }
                }
            ) { Text(stringResource(R.string.group_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun MembersDialog(chat: ChatViewModel, group: Group, onLeft: () -> Unit, onDismiss: () -> Unit) {
    val me = chat.myId.orEmpty()
    val owner = group.owner == me
    val action = rememberAction()
    val candidates = chat.chats.filter { !it.isPending && it.otherId !in group.members }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.group_members)) },
        text = {
            LazyColumn {
                items(group.members) { id ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (id == me) stringResource(R.string.group_you) else chat.displayName(id),
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp)
                        )
                        if (owner && id != me) {
                            TextButton(onClick = { action { GroupRepository.removeMember(group.id, id) } }) {
                                Text(stringResource(R.string.group_remove))
                            }
                        }
                    }
                }
                if (owner) {
                    items(candidates, key = { it.otherId }) { contact ->
                        TextButton(onClick = { action { GroupRepository.addMember(group, contact.otherId) } }) {
                            Text("+ " + chat.displayName(contact.otherId))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.player_close)) } },
        dismissButton = {
            TextButton(onClick = {
                action {
                    if (owner) GroupRepository.delete(group) else GroupRepository.removeMember(group.id, me)
                    onDismiss()
                    onLeft()
                }
            }) {
                Text(
                    stringResource(if (owner) R.string.group_delete else R.string.group_leave),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ChannelPage(
    chat: ChatViewModel,
    vm: PlayerViewModel,
    group: Group,
    channelId: String,
    title: String,
    onBack: () -> Unit
) {
    var messages by remember(channelId) { mutableStateOf<List<GroupMessage>>(emptyList()) }
    var text by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<String?>(null) }
    val action = rememberAction()
    val me = chat.myId.orEmpty()
    val list = rememberLazyListState()

    DisposableEffect(group.id, channelId, group.keys) {
        val listener = GroupRepository.listenMessages(group, channelId) { messages = it }
        onDispose { listener.remove() }
    }
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) list.scrollToItem(messages.lastIndex)
    }

    TopBar("# $title", onBack)
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
        items(messages, key = { it.id }) { message ->
            Column(
                Modifier.fillMaxWidth()
                    .combinedClickable(
                        onClick = { (message.content as? Content.Song)?.let { vm.playTracks(listOf(it.track), 0) } },
                        onLongClick = { if (message.from == me || group.owner == me) deleting = message.id }
                    )
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    if (message.from == me) stringResource(R.string.group_you) else chat.displayName(message.from),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    when (val content = message.content) {
                        is Content.Text -> content.text
                        is Content.Song -> "▶ " + content.track.title
                        else -> stringResource(R.string.group_unreadable)
                    }
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { picking = true }) {
            Icon(Icons.Default.MusicNote, contentDescription = stringResource(R.string.chat_pick_song))
        }
        OutlinedTextField(value = text, onValueChange = { text = it.take(2000) }, modifier = Modifier.weight(1f), maxLines = 4)
        IconButton(
            enabled = text.isNotBlank(),
            onClick = {
                val value = text.trim()
                text = ""
                action { GroupRepository.send(group, channelId, Content.Text(value)) }
            }
        ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.group_send)) }
    }

    if (picking) {
        SongPickerScreen(vm, onPick = { track ->
            picking = false
            action { GroupRepository.send(group, channelId, Content.Song(track)) }
        }, onDismiss = { picking = false })
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.chat_delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    action { GroupRepository.deleteMessage(group.id, channelId, id) }
                }) { Text(stringResource(R.string.chat_delete_for_everyone)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
