package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.LyricLine
import com.ordeliduarte.walksound.player.PlayerViewModel

/** Letra da música. Quando é sincronizada, a linha atual fica destacada, como no Spotify. */
@Composable
fun LyricsPanel(vm: PlayerViewModel, modifier: Modifier = Modifier) {
    val lyrics = vm.lyrics
    val dim = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)

    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            vm.lyricsLoading -> Text(stringResource(R.string.lyrics_loading), color = dim)
            lyrics == null -> Text(
                stringResource(R.string.lyrics_none),
                color = dim,
                textAlign = TextAlign.Center
            )
            lyrics.synced.isNotEmpty() -> SyncedLyrics(vm, lyrics.synced)
            else -> Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Text(
                    lyrics.plain.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun SyncedLyrics(vm: PlayerViewModel, lines: List<LyricLine>) {
    val state = rememberLazyListState()
    val position = vm.positionMs
    val current = remember(lines, position) { lines.indexOfLast { it.timeMs <= position } }
    val dim = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f)

    LaunchedEffect(current) {
        if (current >= 0) state.animateScrollToItem((current - 2).coerceAtLeast(0))
    }

    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 24.dp)
    ) {
        itemsIndexed(lines) { index, line ->
            Text(
                text = line.text.ifBlank { "♪" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (index == current) MaterialTheme.colorScheme.primary else dim,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.seekTo(line.timeMs) }
                    .padding(vertical = 6.dp)
            )
        }
    }
}
