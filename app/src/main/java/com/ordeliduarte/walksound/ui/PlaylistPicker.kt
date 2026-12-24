package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.Playlist
import com.ordeliduarte.walksound.player.PlayerViewModel

/**
 * Escolher uma playlist em tela cheia, no mesmo estilo da Biblioteca:
 * capa, nome e quantidade de músicas. [disabled] mostra as que já não servem (com um check).
 */
@Composable
fun PlaylistPickerScreen(
    vm: PlayerViewModel,
    title: String,
    playlists: List<Playlist>,
    onPick: (Playlist) -> Unit,
    onDismiss: () -> Unit,
    onNew: (() -> Unit)? = null,
    disabled: Set<String> = emptySet()
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.menu_back))
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    if (onNew != null) {
                        item {
                            LibraryRow(
                                cover = null,
                                fallback = Icons.Default.Add,
                                title = stringResource(R.string.lib_new_playlist),
                                subtitle = "",
                                onClick = onNew
                            )
                        }
                    }
                    items(playlists, key = { it.id }) { playlist ->
                        val locked = playlist.id in disabled
                        LibraryRow(
                            cover = PlaylistCovers.uri(context, playlist.id) ?: playlist.tracks.firstOrNull()?.thumbnail,
                            fallback = Icons.Default.MusicNote,
                            title = playlist.name,
                            subtitle = songsCountText(playlist.tracks.size),
                            onClick = { if (!locked) onPick(playlist) },
                            modifier = Modifier.alpha(if (locked) 0.5f else 1f),
                            dragHandle = if (locked) {
                                {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = stringResource(R.string.playlist_already),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else null
                        )
                    }
                    if (playlists.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.picker_empty),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
