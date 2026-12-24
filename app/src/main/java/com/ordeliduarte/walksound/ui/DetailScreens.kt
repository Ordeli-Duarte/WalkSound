package com.ordeliduarte.walksound.ui

import com.ordeliduarte.walksound.chat.ChatViewModel
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.AlbumItem
import com.ordeliduarte.walksound.data.ArtistData
import com.ordeliduarte.walksound.data.ArtistRepo
import com.ordeliduarte.walksound.data.ImageUrls
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.data.YouTubeSource
import com.ordeliduarte.walksound.player.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------- Peças comuns ----------

@Composable
private fun DetailTopBar(onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

/** Tocar, aleatório e baixar tudo. */
@Composable
private fun HeaderActions(
    vm: PlayerViewModel,
    tracks: List<Track>,
    playlistId: String? = null,
    extra: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledIconButton(
            onClick = { vm.playTracks(tracks, 0, playlistId) },
            enabled = tracks.isNotEmpty(),
            modifier = Modifier.size(56.dp)
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.playlist_play), modifier = Modifier.size(32.dp))
        }
        FilledTonalIconButton(onClick = { vm.playTracks(tracks.shuffled(), 0, playlistId) }, enabled = tracks.isNotEmpty()) {
            Icon(Icons.Default.Shuffle, contentDescription = stringResource(R.string.player_shuffle))
        }
        FilledTonalIconButton(onClick = { vm.downloadAll(tracks) }, enabled = tracks.isNotEmpty()) {
            Icon(Icons.Default.Download, contentDescription = stringResource(R.string.playlist_download_all))
        }
        extra()
    }
}

@Composable
private fun DetailSection(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
    )
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) { content() }
}

/** A música sendo arrastada acompanha o dedo, por cima das outras. */
internal fun draggedModifier(state: ReorderState, url: String): Modifier =
    if (state.draggingUrl == url) {
        Modifier.zIndex(1f).graphicsLayer { translationY = state.offset }
    } else Modifier

// ---------- Playlist ----------

@Composable
fun PlaylistPage(vm: PlayerViewModel, chat: ChatViewModel, id: String, onBack: () -> Unit) {
    val playlist = vm.playlists.firstOrNull { it.id == id }
    if (playlist == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var addTarget by remember { mutableStateOf<Track?>(null) }
    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var choosingCover by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val sort = PlaylistSort.from(playlist.sort)
    val tracks = remember(playlist.tracks, sort, vm.plays) {
        sortTracks(playlist.tracks, sort, playlist.addedAt, vm.plays.associate { it.url to it.lastPlayed })
    }
    val canDrag = editing && sort == PlaylistSort.Custom && query.isBlank()
    val reorder = rememberReorderState(tracks)
    val shown = if (canDrag) reorder.order else tracks.matching(query)
    val listState = rememberLazyListState()
    val removeLabel = stringResource(R.string.playlist_remove)

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        DetailTopBar(onBack) {
            IconButton(onClick = { sharing = true }) {
                Icon(Icons.Default.Share, contentDescription = stringResource(R.string.share_playlist))
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.menu_more))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.playlist_rename)) },
                        onClick = {
                            menu = false
                            renaming = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.playlist_delete)) },
                        onClick = {
                            menu = false
                            confirmDelete = true
                        }
                    )
                }
            }
        }

        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    // Toque na capa para escolher outra
                    AsyncImage(
                        model = PlaylistCovers.uri(context, id) ?: playlist.tracks.firstOrNull()?.thumbnail,
                        contentDescription = stringResource(R.string.cover_change),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(160.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { choosingCover = true }
                    )
                    TextButton(onClick = { choosingCover = true }) { Text(stringResource(R.string.cover_change)) }
                    if (playlist.sharedWith != null) {
                        Text(
                            stringResource(R.string.playlist_shared_with, chat.displayName(playlist.sharedWith)),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(playlist.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        listOfNotNull(songsCountText(tracks.size), totalDurationText(vm, tracks)).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
            }
            item {
                HeaderActions(vm, shown, playlistId = id) {
                    FilledTonalIconButton(onClick = { adding = true }) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.playlist_add_songs))
                    }
                }
            }
            item {
                PlaylistToolbar(query, { query = it }, sort) {
                    editing = false
                    vm.setPlaylistSort(id, it.key)
                }
            }
            if (sort == PlaylistSort.Custom && query.isBlank() && tracks.size > 1) {
                item {
                    OrderEditBar(
                        editing = editing,
                        onEdit = { editing = true },
                        onSave = {
                            vm.reorderPlaylist(id, reorder.order.map { it.url })
                            editing = false
                        },
                        onCancel = {
                            reorder.order = tracks
                            editing = false
                        }
                    )
                }
            }
            if (tracks.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.playlist_empty),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            itemsIndexed(shown, key = { _, t -> t.url }) { index, track ->
                TrackRow(
                    track = track,
                    downloaded = track.url in vm.downloadedUrls,
                    downloading = track.url in vm.downloading,
                    showDuration = true,
                    actions = trackActions(
                        vm, track, onAddToPlaylist = { addTarget = it },
                        extra = listOf(RowAction(removeLabel) { vm.removeFromPlaylist(id, track.url) })
                    ),
                    onClick = { vm.playTracks(shown, index, id) },
                    modifier = draggedModifier(reorder, track.url),
                    playing = track.url == vm.currentId,
                    note = adderNote(chat, playlist, track),
                    badge = adderBadge(chat, playlist, track),
                    dragHandle = if (canDrag) {
                        { DragHandle(track.url, reorder, listState) {} }
                    } else null
                )
            }
        }
    }

    AddToPlaylistDialog(vm, addTarget) { addTarget = null }
    CoverDialog(playlist, choosingCover) { choosingCover = false }
    if (sharing) SharePlaylistDialog(chat, playlist) { sharing = false }
    if (adding) {
        AddDownloadedDialog(
            vm = vm,
            existing = playlist.tracks,
            onAdd = { chosen ->
                chosen.forEach { vm.addToPlaylist(id, it) }
                adding = false
            },
            onDismiss = { adding = false }
        )
    }

    if (renaming) {
        NameDialog(
            title = stringResource(R.string.playlist_rename),
            confirmLabel = stringResource(R.string.save),
            initial = playlist.name,
            onConfirm = {
                vm.renamePlaylist(id, it)
                renaming = false
            },
            onDismiss = { renaming = false }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.playlist_delete_title)) },
            text = { Text(stringResource(R.string.playlist_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deletePlaylist(id)
                    onBack()
                }) { Text(stringResource(R.string.playlist_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

// ---------- Músicas baixadas ----------

@Composable
fun DownloadedPage(vm: PlayerViewModel, onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    val sort = PlaylistSort.from(vm.downloadedSort)
    val tracks = remember(vm.downloads, sort, vm.downloadedOrder, vm.plays) {
        val done = vm.downloads.filter { it.isDone }.sortedByDescending { it.addedAt }
        val position = vm.downloadedOrder.withIndex().associate { it.value to it.index }
        // Na ordem personalizada, músicas recém-baixadas entram no começo
        val base = done.map { it.toTrack() }.sortedBy { position[it.url] ?: -1 }
        sortTracks(base, sort, done.associate { it.url to it.addedAt }, vm.plays.associate { it.url to it.lastPlayed })
    }
    val canDrag = editing && sort == PlaylistSort.Custom && query.isBlank()
    val reorder = rememberReorderState(tracks)
    val shown = if (canDrag) reorder.order else tracks.matching(query)
    val listState = rememberLazyListState()
    var addTarget by remember { mutableStateOf<Track?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        DetailTopBar(onBack)
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        stringResource(R.string.dl_downloaded),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        listOfNotNull(songsCountText(tracks.size), totalDurationText(vm, tracks)).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
            }
            item { HeaderActions(vm, shown) }
            item {
                PlaylistToolbar(query, { query = it }, sort) {
                    editing = false
                    vm.updateDownloadedSort(it.key)
                }
            }
            if (sort == PlaylistSort.Custom && query.isBlank() && tracks.size > 1) {
                item {
                    OrderEditBar(
                        editing = editing,
                        onEdit = { editing = true },
                        onSave = {
                            vm.reorderDownloaded(reorder.order.map { it.url })
                            editing = false
                        },
                        onCancel = {
                            reorder.order = tracks
                            editing = false
                        }
                    )
                }
            }
            if (tracks.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.lib_empty),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            itemsIndexed(shown, key = { _, t -> t.url }) { index, track ->
                TrackRow(
                    track = track,
                    downloaded = true,
                    downloading = false,
                    showDuration = false,
                    actions = trackActions(vm, track, onAddToPlaylist = { addTarget = it }),
                    onClick = { vm.playTracks(shown, index) },
                    modifier = draggedModifier(reorder, track.url),
                    playing = track.url == vm.currentId,
                    dragHandle = if (canDrag) {
                        { DragHandle(track.url, reorder, listState) {} }
                    } else null
                )
            }
        }
    }
    AddToPlaylistDialog(vm, addTarget) { addTarget = null }
}

// ---------- Artista ----------

@Composable
fun ArtistPage(
    vm: PlayerViewModel,
    name: String,
    onBack: () -> Unit,
    onOpenAlbum: (AlbumItem) -> Unit
) {
    val state by produceState<Result<ArtistData>?>(null, name) {
        value = withContext(Dispatchers.IO) { runCatching { ArtistRepo.load(name) } }
    }
    var showAll by remember { mutableStateOf(false) }
    var addTarget by remember { mutableStateOf<Track?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        DetailTopBar(onBack)
        val result = state
        when {
            result == null -> Centered { CircularProgressIndicator() }
            result.isFailure -> Centered {
                Text(
                    stringResource(R.string.search_failed),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            }
            else -> {
                val data = result.getOrThrow()
                val visible = if (showAll) data.songs.take(60) else data.songs.take(8)
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(150.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (data.photo != null) {
                                    AsyncImage(
                                        model = data.photo,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(64.dp))
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                data.name.removeSuffix(" - Topic"),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    item { HeaderActions(vm, data.songs) }

                    if (data.songs.isNotEmpty()) {
                        item { DetailSection(stringResource(R.string.artist_songs)) }
                        itemsIndexed(visible) { index, track ->
                            TrackRow(
                                track = track,
                                downloaded = track.url in vm.downloadedUrls,
                                downloading = track.url in vm.downloading,
                                showDuration = true,
                                actions = trackActions(vm, track, onAddToPlaylist = { addTarget = it }),
                                onClick = { vm.playTracks(data.songs, index) },
                                playing = track.url == vm.currentId
                            )
                        }
                        if (!showAll && data.songs.size > 8) {
                            item {
                                TextButton(
                                    onClick = { showAll = true },
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) { Text(stringResource(R.string.artist_more)) }
                            }
                        }
                    }

                    if (data.albums.isNotEmpty()) {
                        item { DetailSection(stringResource(R.string.artist_albums)) }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(data.albums) { _, album ->
                                    Column(
                                        Modifier
                                            .width(140.dp)
                                            .clickable { onOpenAlbum(album) }
                                    ) {
                                        AsyncImage(
                                            model = album.thumbnail,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(140.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            album.name,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
    AddToPlaylistDialog(vm, addTarget) { addTarget = null }
}

// ---------- Álbum ----------

@Composable
fun AlbumPage(vm: PlayerViewModel, album: AlbumItem, onBack: () -> Unit) {
    val state by produceState<Result<List<Track>>?>(null, album.url) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                YouTubeSource.playlistTracks(album.url).second
                    .map { it.copy(thumbnail = it.thumbnail ?: album.thumbnail) }
            }
        }
    }
    var addTarget by remember { mutableStateOf<Track?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        DetailTopBar(onBack)
        val result = state
        when {
            result == null -> Centered { CircularProgressIndicator() }
            result.isFailure -> Centered {
                Text(
                    stringResource(R.string.search_failed),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            }
            else -> {
                val tracks = result.getOrThrow()
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(
                                model = ImageUrls.large(album.thumbnail),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(200.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                album.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                album.artist.removeSuffix(" - Topic"),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                    item {
                        HeaderActions(vm, tracks) {
                            FilledTonalIconButton(
                                onClick = { vm.savePlaylist(album.name, tracks) },
                                enabled = tracks.isNotEmpty()
                            ) {
                                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.playlist_save))
                            }
                        }
                    }
                    itemsIndexed(tracks, key = { _, t -> t.url }) { index, track ->
                        TrackRow(
                            track = track,
                            downloaded = track.url in vm.downloadedUrls,
                            downloading = track.url in vm.downloading,
                            showDuration = true,
                            actions = trackActions(vm, track, onAddToPlaylist = { addTarget = it }),
                            onClick = { vm.playTracks(tracks, index) },
                            playing = track.url == vm.currentId
                        )
                    }
                }
            }
        }
    }
    AddToPlaylistDialog(vm, addTarget) { addTarget = null }
}

/** "Adicionada por Você/Nome", só nas playlists em conjunto. */
@Composable
private fun adderNote(chat: ChatViewModel, playlist: com.ordeliduarte.walksound.data.Playlist, track: com.ordeliduarte.walksound.data.Track): String? {
    val friend = playlist.sharedWith ?: return null
    val who = when (playlist.adders[com.ordeliduarte.walksound.data.songKey(track.url)]) {
        "me" -> stringResource(R.string.group_you)
        "other" -> chat.displayName(friend)
        else -> return null
    }
    return stringResource(R.string.playlist_added_by, who)
}

/** Foto de quem adicionou a música. */
private fun adderBadge(chat: ChatViewModel, playlist: com.ordeliduarte.walksound.data.Playlist, track: com.ordeliduarte.walksound.data.Track): (@Composable () -> Unit)? {
    val friend = playlist.sharedWith ?: return null
    return when (playlist.adders[com.ordeliduarte.walksound.data.songKey(track.url)]) {
        "me" -> { { MyAvatar(24.dp) } }
        "other" -> { { PeerAvatar(chat, friend, 24.dp) } }
        else -> null
    }
}
