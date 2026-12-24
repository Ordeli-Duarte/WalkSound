package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.DayTime
import com.ordeliduarte.walksound.data.ListenStats
import com.ordeliduarte.walksound.data.PeriodStats
import com.ordeliduarte.walksound.data.RankItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Tempo com horas, minutos e segundos exatos (por exemplo, 1 h 02 min 05 s). */
internal fun formatListened(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    fun two(n: Long) = n.toString().padStart(2, '0')
    return when {
        h > 0 -> "$h h ${two(m)} min ${two(s)} s"
        m > 0 -> "$m min ${two(s)} s"
        else -> "$s s"
    }
}

/** Estatísticas de escuta: tempo exato, últimos dias e rankings por tempo, no estilo do Spotify. */
@Composable
fun StatsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var period by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf<PeriodStats?>(null) }
    var days by remember { mutableStateOf<List<DayTime>>(emptyList()) }

    LaunchedEffect(period) {
        val ym = ListenStats.monthOf(System.currentTimeMillis())
        val year = ym / 100
        val (from, to) = when (period) {
            0 -> ym to ym
            1 -> (year * 100 + 1) to (year * 100 + 12)
            else -> ListenStats.ALL_FROM to ListenStats.ALL_TO
        }
        val loaded = withContext(Dispatchers.IO) {
            ListenStats.compute(context, from, to) to ListenStats.lastDays(context, 14)
        }
        stats = loaded.first
        days = loaded.second
    }

    PageFrame(stringResource(R.string.stats_title), onBack) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.stats_month, R.string.stats_year, R.string.stats_all).forEachIndexed { index, label ->
                FilterChip(selected = period == index, onClick = { period = index }, label = { Text(stringResource(label)) })
            }
        }
        val s = stats ?: return@PageFrame
        SettingsCard {
            Text(stringResource(R.string.stats_total), style = MaterialTheme.typography.labelLarge, color = dim())
            Text(
                formatListened(s.totalMs),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(stringResource(R.string.wrapped_plays, s.plays), color = dim())
            Text(stringResource(R.string.stats_note), style = MaterialTheme.typography.bodySmall, color = dim())
        }
        if (days.any { it.ms > 0 }) {
            SettingsCard {
                Text(stringResource(R.string.stats_last_days), style = MaterialTheme.typography.titleMedium)
                DaysChart(days)
            }
        }
        if (s.plays == 0 && s.totalMs == 0L) {
            SettingsCard { Text(stringResource(R.string.wrapped_empty), color = dim()) }
            return@PageFrame
        }
        TimeRankCard(stringResource(R.string.wrapped_top_artists), s.artists)
        TimeRankCard(stringResource(R.string.wrapped_top_songs), s.songs)
        TimeRankCard(stringResource(R.string.wrapped_top_genres), s.genres)
    }
}

@Composable
private fun DaysChart(days: List<DayTime>) {
    val max = (days.maxOfOrNull { it.ms } ?: 0L).coerceAtLeast(1L)
    val bar = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.fillMaxWidth().height(120.dp).padding(top = 8.dp)) {
        val n = days.size
        val gap = 6.dp.toPx()
        val width = (size.width - gap * (n - 1)) / n
        val minHeight = 4.dp.toPx()
        days.forEachIndexed { i, day ->
            val h = ((day.ms.toFloat() / max) * size.height).coerceAtLeast(minHeight)
            drawRoundRect(
                color = if (day.ms > 0) bar else empty,
                topLeft = Offset(i * (width + gap), size.height - h),
                size = Size(width, h),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
        }
    }
    val format = SimpleDateFormat("dd/MM", Locale.getDefault())
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(format.format(Date(days.first().dayStartMs)), style = MaterialTheme.typography.bodySmall, color = dim())
        Text(formatListened(max), style = MaterialTheme.typography.bodySmall, color = dim())
        Text(format.format(Date(days.last().dayStartMs)), style = MaterialTheme.typography.bodySmall, color = dim())
    }
}

@Composable
private fun TimeRankCard(title: String, rows: List<RankItem>) {
    if (rows.isEmpty()) return
    val top = rows.first().ms.coerceAtLeast(1L)
    SettingsCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        rows.forEachIndexed { index, row ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${index + 1}. ${row.label}", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatListened(row.ms), color = dim())
                }
                LinearProgressIndicator(
                    progress = { row.ms.toFloat() / top },
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
                Text(stringResource(R.string.wrapped_story_times, row.plays), style = MaterialTheme.typography.bodySmall, color = dim())
            }
        }
    }
}
