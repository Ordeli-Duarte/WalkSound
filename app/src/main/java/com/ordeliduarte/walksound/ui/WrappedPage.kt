package com.ordeliduarte.walksound.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.Listen
import com.ordeliduarte.walksound.data.ListenLog
import com.ordeliduarte.walksound.data.ListenStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.max

private fun yearOf(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.YEAR)

/**
 * A retrospectiva só abre junto com a do Spotify, que sai sempre na quarta-feira depois do
 * Thanksgiving dos EUA (1/12/2021, 30/11/2022, 29/11/2023, 4/12/2024, 3/12/2025...).
 */
object WrappedRelease {
    fun at(year: Int): Long {
        val c = Calendar.getInstance()
        c.clear()
        var thursdays = 0
        var day = 1
        while (true) {
            c.set(year, Calendar.NOVEMBER, day)
            if (c.get(Calendar.DAY_OF_WEEK) == Calendar.THURSDAY && ++thursdays == 4) break
            day++
        }
        c.add(Calendar.DAY_OF_MONTH, 6)
        return c.timeInMillis
    }

    fun isOpen(year: Int, now: Long = System.currentTimeMillis()) = now >= at(year)
}

class WrappedStats(
    val year: Int,
    val minutes: Long,
    val plays: Int,
    val artists: List<Pair<String, Int>>,
    val songs: List<Pair<String, Int>>,
    val genres: List<Pair<String, Int>>
)

private fun statsOf(all: List<Listen>, year: Int, totalMs: Long): WrappedStats {
    val list = all.filter { yearOf(it.timeMs) == year }
    fun top(key: (Listen) -> String, skipBlank: Boolean = false) =
        list.map(key).filter { !skipBlank || it.isNotEmpty() }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
    return WrappedStats(
        year, totalMs / 60_000, list.size,
        top({ it.artist }), top({ it.artist + " — " + it.title }), top({ it.genre }, skipBlank = true)
    )
}

/** Tela da retrospectiva: resumo do ano e, quando liberada, a apresentação em cartões. */
@Composable
fun WrappedPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var listens by remember { mutableStateOf<List<Listen>?>(null) }
    var year by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR)) }
    var totals by remember { mutableStateOf<Map<Int, Long>>(emptyMap()) }
    var story by remember { mutableStateOf<WrappedStats?>(null) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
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
        totals = withContext(Dispatchers.IO) {
            (loaded.map { yearOf(it.timeMs) } + Calendar.getInstance().get(Calendar.YEAR)).distinct()
                .associateWith { ListenStats.yearMs(context, it) }
        }
        listens = loaded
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
        val thisYear = Calendar.getInstance().get(Calendar.YEAR)
        val years = (all.map { yearOf(it.timeMs) } + thisYear).distinct().sortedDescending()
        val selected = if (year in years) year else years.first()
        if (years.size > 1) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                years.forEach { y -> FilterChip(selected = y == selected, onClick = { year = y }, label = { Text("$y") }) }
            }
        }

        // Antes da liberação, só mostra quando ela abre
        if (!WrappedRelease.isOpen(selected)) {
            val date = DateFormat.getDateInstance(DateFormat.LONG).format(Date(WrappedRelease.at(selected)))
            SettingsCard {
                Text(
                    stringResource(R.string.wrapped_locked, selected, date),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            return@PageFrame
        }

        val stats = statsOf(all, selected, totals[selected] ?: 0L)
        if (stats.plays == 0) {
            SettingsCard { Text(stringResource(R.string.wrapped_empty), color = dim()) }
            return@PageFrame
        }

        Button(onClick = { story = stats }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.wrapped_open))
        }
        SettingsCard {
            Text("$selected", style = MaterialTheme.typography.labelLarge, color = dim())
            Text(
                stringResource(R.string.wrapped_minutes, stats.minutes),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(stringResource(R.string.wrapped_plays, stats.plays), color = dim())
        }
        RankCard(stringResource(R.string.wrapped_top_artists), stats.artists)
        RankCard(stringResource(R.string.wrapped_top_songs), stats.songs)
        if (stats.genres.isNotEmpty()) RankCard(stringResource(R.string.wrapped_top_genres), stats.genres)
        TextButton(onClick = { exporter.launch("walksound-retrospectiva.txt") }) {
            Text(stringResource(R.string.wrapped_export))
        }
    }

    story?.let { WrappedStory(it, onExport = { exporter.launch("walksound-retrospectiva.txt") }) { story = null } }
}

@Composable
private fun RankCard(title: String, rows: List<Pair<String, Int>>) {
    SettingsCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        rows.forEachIndexed { index, (name, count) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${index + 1}. $name", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$count", color = dim())
            }
        }
    }
}

private enum class Slide { Intro, Minutes, Artist, Song, Genre, Summary }

private const val SLIDE_MS = 6000

/** Apresentação em cartões, como a do Spotify: toque para avançar ou voltar. */
@Composable
private fun WrappedStory(stats: WrappedStats, onExport: () -> Unit, onClose: () -> Unit) {
    val slides = remember(stats) {
        buildList {
            add(Slide.Intro)
            add(Slide.Minutes)
            if (stats.artists.isNotEmpty()) add(Slide.Artist)
            if (stats.songs.isNotEmpty()) add(Slide.Song)
            if (stats.genres.isNotEmpty()) add(Slide.Genre)
            add(Slide.Summary)
        }
    }
    val last = slides.lastIndex
    var index by remember { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }
    val accent = MaterialTheme.colorScheme.primary
    val hue = remember(accent) { FloatArray(3).also { android.graphics.Color.colorToHSV(accent.toArgb(), it) }[0] }

    // Avança sozinho; o último cartão fica parado
    LaunchedEffect(index) {
        progress.snapTo(0f)
        if (index < last) {
            progress.animateTo(1f, tween(SLIDE_MS, easing = LinearEasing))
            index++
        } else {
            progress.snapTo(1f)
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(last) {
                    detectTapGestures { offset ->
                        if (offset.x < size.width / 3f) index = max(0, index - 1) else if (index < last) index++
                    }
                }
        ) {
            AnimatedContent(
                targetState = index,
                transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(350)) },
                label = "slide"
            ) { i ->
                val shift = i * 55f
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(Color.hsv((hue + shift) % 360f, 0.7f, 0.6f), Color.hsv((hue + shift + 35f) % 360f, 0.85f, 0.22f))
                        )
                    ),
                    contentAlignment = Alignment.Center
                ) { SlideBody(slides[i], stats, onExport, onClose) }
            }
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    slides.indices.forEach { j ->
                        LinearProgressIndicator(
                            progress = { if (j < index) 1f else if (j == index) progress.value else 0f },
                            modifier = Modifier.weight(1f).height(3.dp),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.3f)
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.player_close), tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlideBody(slide: Slide, stats: WrappedStats, onExport: () -> Unit, onClose: () -> Unit) {
    val white = Color.White
    Column(
        Modifier.fillMaxSize().padding(32.dp).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        when (slide) {
            Slide.Intro -> {
                Text(stringResource(R.string.wrapped_title), color = white.copy(alpha = 0.8f), style = MaterialTheme.typography.titleLarge)
                Text("${stats.year}", color = white, fontSize = 88.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.wrapped_story_intro), color = white, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            }
            Slide.Minutes -> {
                var go by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { go = true }
                val shown by animateIntAsState(if (go) stats.minutes.toInt() else 0, tween(1800), label = "minutes")
                Text(stringResource(R.string.wrapped_story_listened), color = white.copy(alpha = 0.85f), style = MaterialTheme.typography.titleLarge)
                Text("$shown", color = white, fontSize = 84.sp, fontWeight = FontWeight.Black)
                Text(stringResource(R.string.wrapped_story_minutes_unit), color = white, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.wrapped_plays, stats.plays), color = white.copy(alpha = 0.8f))
            }
            Slide.Artist -> BigRank(stringResource(R.string.wrapped_story_top_artist), stats.artists)
            Slide.Song -> BigRank(stringResource(R.string.wrapped_story_top_song), stats.songs)
            Slide.Genre -> BigRank(stringResource(R.string.wrapped_story_top_genre), stats.genres)
            Slide.Summary -> {
                Text(stringResource(R.string.wrapped_story_summary), color = white, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                SummaryList(stringResource(R.string.wrapped_top_artists), stats.artists)
                SummaryList(stringResource(R.string.wrapped_top_songs), stats.songs)
                if (stats.genres.isNotEmpty()) SummaryList(stringResource(R.string.wrapped_top_genres), stats.genres)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExport) { Text(stringResource(R.string.wrapped_export), color = white) }
                    Button(onClick = onClose) { Text(stringResource(R.string.player_close)) }
                }
            }
        }
    }
}

/** O primeiro lugar em destaque, com os próximos embaixo. */
@Composable
private fun BigRank(label: String, rows: List<Pair<String, Int>>) {
    val white = Color.White
    Text(label, color = white.copy(alpha = 0.85f), style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(12.dp))
    Text(rows.first().first, color = white, fontSize = 34.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    Text(stringResource(R.string.wrapped_story_times, rows.first().second), color = white.copy(alpha = 0.8f))
    Spacer(Modifier.height(24.dp))
    rows.drop(1).forEachIndexed { i, (name, count) ->
        Text("${i + 2}. $name · $count", color = white.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 2.dp))
    }
}

@Composable
private fun SummaryList(title: String, rows: List<Pair<String, Int>>) {
    val white = Color.White
    Text(title, color = white.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    rows.take(3).forEachIndexed { i, (name, _) ->
        Text("${i + 1}. $name", color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
