package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.ArtistItem
import com.ordeliduarte.walksound.data.ImageUrls
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.player.ImportState
import com.ordeliduarte.walksound.player.PlayerViewModel

@Composable
fun SearchScreen(vm: PlayerViewModel, onOpenArtist: (String) -> Unit) {
    val focus = LocalFocusManager.current
    var addTarget by remember { mutableStateOf<Track?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (vm.query.isNotEmpty()) {
                    IconButton(onClick = vm::clearQuery) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.search_clear_field))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                focus.clearFocus()
                vm.search()
            })
        )

        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
            FilterChip(
                selected = !vm.youtubeSource,
                onClick = { vm.chooseSource(false) },
                label = { Text("YouTube Music") }
            )
            Spacer(Modifier.width(8.dp))
            FilterChip(
                selected = vm.youtubeSource,
                onClick = { vm.chooseSource(true) },
                label = { Text("YouTube") }
            )
        }
        if (vm.youtubeSource) {
            Text(
                stringResource(R.string.source_youtube_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            )
        }

        vm.playbackError?.let {
            Text(
                stringResource(R.string.play_error, it),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        val error = vm.searchError
        when {
            vm.query.isBlank() -> HistoryList(vm)
            vm.isImportLink(vm.query) && !vm.showingVideo -> ImportPanel(vm)
            vm.searching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            error == R.string.error_connection || error == R.string.search_failed ->
                ErrorState(stringResource(error), onRetry = { vm.search() })
            error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(error), color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                // Artistas parecidos com o que você digitou
                if (vm.artists.isNotEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.artists_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            items(vm.artists) { artist -> ArtistChip(artist) { onOpenArtist(artist.name) } }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
                itemsIndexed(vm.results) { index, track ->
                    TrackRow(
                        track = track,
                        downloaded = track.url in vm.downloadedUrls,
                        downloading = track.url in vm.downloading,
                        showDuration = true,
                        actions = trackActions(vm, track, onAddToPlaylist = { addTarget = it }),
                        onClick = { vm.play(index) },
                        playing = track.url == vm.currentId
                    )
                }
            }
        }
    }

    AddToPlaylistDialog(vm, addTarget) { addTarget = null }
}

/** Foto redonda e nome de um artista. */
@Composable
private fun ArtistChip(artist: ArtistItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(92.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (artist.thumbnail != null) {
                AsyncImage(
                    model = artist.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Default.Person, contentDescription = null)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            artist.name.removeSuffix(" - Topic"),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/** Mostra o andamento da importação de um link colado na busca. */
@Composable
private fun ImportPanel(vm: PlayerViewModel) {
    Column(Modifier.fillMaxWidth().padding(24.dp)) {
        when (val state = vm.importState) {
            ImportState.Idle -> Text(
                stringResource(R.string.import_press_search),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
            is ImportState.Running -> {
                if (state.total > 0) {
                    Text(stringResource(R.string.import_running, state.done, state.total))
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { state.done / state.total.toFloat() },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    CircularProgressIndicator()
                }
            }
            is ImportState.Done -> Text(
                stringResource(R.string.import_done, state.playlist, state.added, state.missing)
            )
            is ImportState.Failed -> Text(
                stringResource(state.message),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

/** Pesquisas recentes, com opção de apagar uma ou todas. */
private val GENRES = listOf(
    "Pop" to "pop hits", "Rock" to "rock classics", "Hip Hop" to "hip hop hits", "Rap" to "rap nacional",
    "Funk" to "funk brasil", "Sertanejo" to "sertanejo hits", "MPB" to "MPB", "Samba" to "samba",
    "Pagode" to "pagode", "Forró" to "forró", "Electronic" to "electronic dance music", "Lo-fi" to "lofi hip hop",
    "Jazz" to "jazz", "Classical" to "classical music", "Reggae" to "reggae", "Metal" to "heavy metal",
    "R&B" to "r&b soul", "Indie" to "indie", "K-Pop" to "k-pop", "Gospel" to "gospel"
)

/** Histórico de pesquisas e, embaixo, os gêneros para explorar. */
@Composable
private fun HistoryList(vm: PlayerViewModel) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (vm.searchHistory.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.search_history_empty),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.search_history_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = vm::clearHistory) { Text(stringResource(R.string.search_history_clear)) }
                }
            }
            items(vm.searchHistory) { text ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.searchFor(text) }
                        .padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.removeFromHistory(text) }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.search_remove))
                    }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.genre_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)
            )
        }
        items(GENRES.chunked(2)) { row ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { (label, query) ->
                    Surface(
                        onClick = { vm.searchFor(query) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            label,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
