package com.ordeliduarte.walksound.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.Track
import com.ordeliduarte.walksound.player.PlayerViewModel
import com.ordeliduarte.walksound.settings.SettingsViewModel
import java.util.Calendar

@Composable
fun HomeScreen(vm: PlayerViewModel, settings: SettingsViewModel, onOpenSettings: () -> Unit) {
    // Ao abrir o Início, atualiza as recomendações se o seu gosto mudou
    LaunchedEffect(Unit) { vm.refreshRecommendations() }

    val recent = remember(vm.plays) {
        vm.plays.sortedByDescending { it.lastPlayed }.take(12).map { it.toTrack() }
    }
    val top = remember(vm.plays) {
        vm.plays.filter { it.count > 0 }.sortedByDescending { it.count }.take(12).map { it.toTrack() }
    }
    val tiles = recent.take(6)
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> R.string.greeting_morning
            in 12..17 -> R.string.greeting_afternoon
            else -> R.string.greeting_evening
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // Topo: foto de perfil (abre as configurações) e saudação
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileAvatar(settings, 40.dp, Modifier.clickable(onClick = onOpenSettings))
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(greeting),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (vm.plays.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.home_empty),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // Acesso rápido: grade de 2 colunas com as últimas ouvidas
        itemsIndexed(tiles.chunked(2)) { rowIndex, pair ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEachIndexed { i, track ->
                    QuickTile(track, track.url in vm.downloadedUrls, track.url == vm.currentId, Modifier.weight(1f)) { vm.playTracks(tiles, rowIndex * 2 + i) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        if (vm.mixes.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.home_mixes)) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(vm.mixes) { _, mix ->
                        Column(
                            Modifier
                                .width(150.dp)
                                .clickable { vm.playTracks(mix.tracks, 0) }
                        ) {
                            Cover(mix.tracks.firstOrNull()?.thumbnail, 150, 10)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.mix_of, mix.artist),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        if (recent.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.home_recent)) }
            item { TrackCards(recent, vm) }
        }

        if (top.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.home_top)) }
            item { TrackCards(top, vm) }
        }

        if (vm.recommended.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.home_recommended)) }
            item { TrackCards(vm.recommended, vm) }
        }
    }
}

@Composable
private fun QuickTile(track: Track, downloaded: Boolean, playing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(track.thumbnail, 56, 0)
        if (downloaded) {
            Spacer(Modifier.width(8.dp))
            OfflineDot()
        }
        Text(
            track.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (playing) MaterialTheme.colorScheme.primary else Color.Unspecified,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 10.dp)
    )
}

@Composable
private fun TrackCards(tracks: List<Track>, vm: PlayerViewModel) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(tracks) { index, track ->
            Column(
                Modifier
                    .width(130.dp)
                    .clickable { vm.playTracks(tracks, index) }
            ) {
                Cover(track.thumbnail, 130, 8)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track.url in vm.downloadedUrls) {
                        OfflineDot()
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        track.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Medium,
                        color = if (track.url == vm.currentId) MaterialTheme.colorScheme.primary else Color.Unspecified
                    )
                }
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
private fun Cover(url: String?, sizeDp: Int, cornerDp: Int) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(cornerDp.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    )
}
