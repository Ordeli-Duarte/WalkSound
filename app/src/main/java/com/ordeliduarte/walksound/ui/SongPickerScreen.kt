package com.ordeliduarte.walksound.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.data.songKey
import com.ordeliduarte.walksound.player.PlayerViewModel

private const val DOWNLOADED = "downloaded"
private const val RECENT = "recent"

/** Escolher uma música para enviar, organizado como a Biblioteca. */
@Composable
fun SongPickerScreen(vm: PlayerViewModel, onPick: (Track) -> Unit, onDismiss: () -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val context = LocalContext.current

    val downloaded = remember(vm.downloads) {
        vm.downloads.filter { it.isDone }.sortedByDescending { it.addedAt }.map { it.toTrack() }
    }
    val recent = remember(vm.plays) { vm.plays.sortedByDescending { it.lastPlayed }.take(30).map { it.toTrack() } }
    val playlist = vm.playlists.firstOrNull { it.id == open }
    val title = when (open) {
        DOWNLOADED -> stringResource(R.string.dl_downloaded)
        RECENT -> stringResource(R.string.sort_played)
        null -> stringResource(R.string.chat_pick_song)
        else -> playlist?.name.orEmpty()
    }
    val songs = when (open) {
        DOWNLOADED -> downloaded
        RECENT -> recent
        // Na tela inicial, a pesquisa procura em tudo
        null -> if (query.isBlank()) emptyList()
        else (downloaded + vm.playlists.flatMap { it.tracks } + recent).distinctBy { songKey(it.url) }
        else -> playlist?.tracks.orEmpty()
    }.matching(query)

    fun back() {
        query = ""
        if (open != null) open = null else onDismiss()
    }

    Dialog(
        onDismissRequest = { back() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BackHandler { back() }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    placeholder = { Text(stringResource(R.string.chat_search_songs)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                            }
                        }
                    }
                )
                LazyColumn(Modifier.fillMaxSize()) {
                    if (open == null && query.isBlank()) {
                        if (vm.hasMedia && vm.currentId.isNotEmpty()) {
                            item {
                                LibraryRow(
                                    cover = vm.currentTrack().thumbnail,
                                    fallback = Icons.Default.MusicNote,
                                    title = vm.title,
                                    subtitle = stringResource(R.string.chat_now_playing),
                                    onClick = { onPick(vm.currentTrack()) }
                                )
                            }
                        }
                        item {
                            LibraryRow(
                                cover = null,
                                fallback = Icons.Default.Download,
                                title = stringResource(R.string.dl_downloaded),
                                subtitle = songsCountText(downloaded.size),
                                onClick = { open = DOWNLOADED }
                            )
                        }
                        item {
                            LibraryRow(
                                cover = null,
                                fallback = Icons.Default.History,
                                title = stringResource(R.string.sort_played),
                                subtitle = songsCountText(recent.size),
                                onClick = { open = RECENT }
                            )
                        }
                        items(vm.playlists, key = { it.id }) { item ->
                            LibraryRow(
                                cover = PlaylistCovers.uri(context, item.id) ?: item.tracks.firstOrNull()?.thumbnail,
                                fallback = Icons.Default.MusicNote,
                                title = item.name,
                                subtitle = songsCountText(item.tracks.size),
                                onClick = { open = item.id }
                            )
                        }
                    } else {
                        items(songs.distinctBy { it.url }, key = { it.url }) { track ->
                            LibraryRow(
                                cover = track.thumbnail,
                                fallback = Icons.Default.MusicNote,
                                title = track.title,
                                subtitle = track.artist.removeSuffix(" - Topic"),
                                onClick = { onPick(track) }
                            )
                        }
                    }
                }
            }
        }
    }
}
