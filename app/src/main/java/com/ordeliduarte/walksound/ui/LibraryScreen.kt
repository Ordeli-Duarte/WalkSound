package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.player.PlayerViewModel

/** Músicas baixadas: tocam sem internet. */
@Composable
fun LibraryScreen(vm: PlayerViewModel) {
    val tracks = remember(vm.downloads) {
        vm.downloads.filter { it.isDone }.sortedByDescending { it.addedAt }.map { it.toTrack() }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            stringResource(R.string.tab_library),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(16.dp)
        )
        if (tracks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.lib_empty),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(tracks) { index, track ->
                    TrackRow(
                        track = track,
                        downloaded = true,
                        downloading = false,
                        showDuration = false,
                        onClick = { vm.playTracks(tracks, index) },
                        onDownload = { },
                        onRemove = { vm.removeDownload(track.url) }
                    )
                }
            }
        }
    }
}
