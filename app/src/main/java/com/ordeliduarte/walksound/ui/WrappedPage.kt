package com.ordeliduarte.walksound.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.Listen
import com.ordeliduarte.walksound.data.ListenLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

private fun yearOf(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.YEAR)

/** A retrospectiva: o que mais foi ouvido no ano, no estilo do Spotify. */
@Composable
fun WrappedPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var listens by remember { mutableStateOf<List<Listen>?>(null) }
    var year by remember { mutableStateOf(Calendar.getInstance().get(Calendar.YEAR)) }

    LaunchedEffect(Unit) {
        listens = withContext(Dispatchers.IO) {
            var all = ListenLog.readAll(context)
            // Descobre o gênero de quem ainda está em branco (no máximo 25 artistas por vez)
            val blanks = all.filter { it.genre.isEmpty() }.distinctBy { it.artist }.take(25)
            if (blanks.isNotEmpty()) {
                val found = blanks.associate { it.artist to ListenLog.genreOf(context, it.artist, it.title) }
                if (found.values.any { it.isNotEmpty() }) {
                    all = all.map { if (it.genre.isEmpty()) it.copy(genre = found[it.artist].orEmpty()) else it }
                    ListenLog.rewrite(context, all)
                }
            }
            all
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.use { out -> ListenLog.file(context).inputStream().use { it.copyTo(out) } }
        }
    }

    PageFrame(stringResource(R.string.wrapped_title), onBack) {
        val all = listens
        if (all == null) {
            Text(stringResource(R.string.editor_working))
            return@PageFrame
        }
        val years = (all.map { yearOf(it.timeMs) } + Calendar.getInstance().get(Calendar.YEAR)).distinct().sortedDescending()
        val selected = if (year in years) year else years.first()
        if (years.size > 1) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                years.forEach { y -> FilterChip(selected = y == selected, onClick = { year = y }, label = { Text("$y") }) }
            }
        }
        val list = all.filter { yearOf(it.timeMs) == selected }
        if (list.isEmpty()) {
            SettingsCard { Text(stringResource(R.string.wrapped_empty), color = dim()) }
            return@PageFrame
        }

        val minutes = list.sumOf { it.seconds } / 60
        SettingsCard {
            Text("$selected", style = MaterialTheme.typography.labelLarge, color = dim())
            Text(
                stringResource(R.string.wrapped_minutes, minutes),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(stringResource(R.string.wrapped_plays, list.size), color = dim())
        }
        val genres = list.filter { it.genre.isNotEmpty() }.groupingBy { it.genre }.eachCount().entries.sortedByDescending { it.value }
        if (genres.isNotEmpty()) {
            SettingsCard {
                Text(stringResource(R.string.wrapped_top_genre), style = MaterialTheme.typography.labelLarge, color = dim())
                Text(genres.first().key, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }
        RankCard(stringResource(R.string.wrapped_top_artists), list.groupingBy { it.artist }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key to it.value })
        RankCard(
            stringResource(R.string.wrapped_top_songs),
            list.groupingBy { it.artist + " — " + it.title }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
        )
        if (genres.isNotEmpty()) RankCard(stringResource(R.string.wrapped_top_genres), genres.take(5).map { it.key to it.value })

        TextButton(onClick = { exporter.launch("walksound-retrospectiva.txt") }) {
            Text(stringResource(R.string.wrapped_export))
        }
    }
}

@Composable
private fun RankCard(title: String, rows: List<Pair<String, Int>>) {
    SettingsCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        rows.forEachIndexed { index, (name, count) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${index + 1}. $name", modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text("$count", color = dim())
            }
        }
    }
}
