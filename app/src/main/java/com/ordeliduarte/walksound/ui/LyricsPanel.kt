package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.player.PlayerViewModel

/**
 * Letra da música, num cartão embaixo do player (como no Spotify): você rola a tela para lê-la.
 * Quando é sincronizada, a linha atual fica destacada e tocar numa linha pula para ela.
 */
@Composable
fun LyricsCard(vm: PlayerViewModel, modifier: Modifier = Modifier) {
    val lyrics = vm.lyrics
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                stringResource(R.string.player_lyrics),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))

            when {
                vm.lyricsLoading -> Text(stringResource(R.string.lyrics_loading), color = dim)
                lyrics == null -> Text(stringResource(R.string.lyrics_none), color = dim)
                lyrics.synced.isNotEmpty() -> {
                    val position = vm.positionMs
                    val current = lyrics.synced.indexOfLast { it.timeMs <= position }
                    lyrics.synced.forEachIndexed { index, line ->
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
                else -> Text(lyrics.plain.orEmpty(), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
