package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.player.PlayerViewModel

@Composable
fun HomeScreen(vm: PlayerViewModel) {
    // Ao abrir o Início, atualiza as recomendações se o seu gosto mudou
    LaunchedEffect(Unit) { vm.refreshRecommendations() }

    val recent = remember(vm.plays) {
        vm.plays.sortedByDescending { it.lastPlayed }.take(12).map { it.toTrack() }
    }
    val top = remember(vm.plays) {
        vm.plays.filter { it.count > 0 }.sortedByDescending { it.count }.take(10)
    }
    val topTracks = remember(top) { top.map { it.toTrack() } }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Text(
                "Início",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(16.dp)
            )
        }

        if (vm.plays.isEmpty()) {
            item {
                Text(
                    "Ouça algumas músicas na aba Buscar. Aqui vão aparecer as que você mais ouve e recomendações para você.",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        if (recent.isNotEmpty()) {
            item { SectionTitle("Ouvidas recentemente") }
            item { TrackCards(recent, vm) }
        }

        if (top.isNotEmpty()) {
            item { SectionTitle("Mais ouvidas") }
            itemsIndexed(top) { index, stat ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.playTracks(topTracks, index) }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.width(28.dp)
                    )
                    Cover(stat.thumbnail, 48)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stat.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stat.artist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }
                    Text(
                        "${stat.count}×",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
            }
        }

        if (vm.mixes.isNotEmpty()) {
            item { SectionTitle("Playlists para você") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(vm.mixes) { _, mix ->
                        Column(
                            Modifier
                                .width(140.dp)
                                .clickable { vm.playTracks(mix.tracks, 0) }
                        ) {
                            Cover(mix.tracks.firstOrNull()?.thumbnail, 140)
                            Spacer(Modifier.height(6.dp))
                            Text(mix.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${mix.tracks.size} músicas",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }

        if (vm.recommended.isNotEmpty()) {
            item { SectionTitle("Músicas recomendadas") }
            item { TrackCards(vm.recommended, vm) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
    )
}

@Composable
private fun TrackCards(tracks: List<Track>, vm: PlayerViewModel) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(tracks) { index, track ->
            Column(
                Modifier
                    .width(120.dp)
                    .clickable { vm.playTracks(tracks, index) }
            ) {
                Cover(track.thumbnail, 120)
                Spacer(Modifier.height(6.dp))
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    track.artist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
private fun Cover(url: String?, sizeDp: Int) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1C1C1E))
    )
}
