package com.ordeliduarte.walksound.data

import android.content.Context
import java.util.Calendar

/** Uma linha de ranking: quanto tempo e quantas vezes. */
class RankItem(val label: String, val ms: Long, val plays: Int)

class PeriodStats(
    val totalMs: Long,
    val plays: Int,
    val artists: List<RankItem>,
    val songs: List<RankItem>,
    val genres: List<RankItem>
)

/** Tempo ouvido por dia, dos [count] últimos dias (o mais antigo primeiro). */
class DayTime(val dayStartMs: Long, val ms: Long)

/**
 * Estatísticas de escuta. Depois que a contagem exata começou, o tempo vem do [ListenTime];
 * antes disso só existe o registro de "músicas ouvidas", então usa a duração delas como estimativa.
 */
object ListenStats {
    const val ALL_FROM = 0
    const val ALL_TO = 999912

    fun monthOf(ms: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        return c.get(Calendar.YEAR) * 100 + (c.get(Calendar.MONTH) + 1)
    }

    fun compute(context: Context, from: Int, to: Int): PeriodStats {
        val snap = ListenTime.snapshot(context)
        val listens = ListenLog.readAll(context).filter { monthOf(it.timeMs) in from..to }

        val songMs = HashMap<Pair<String, String>, Long>()
        snap.songs.filter { it.month in from..to }.forEach { s ->
            val key = s.artist to s.title
            songMs[key] = (songMs[key] ?: 0L) + s.ms
        }
        listens.filter { it.timeMs < snap.since }.forEach { l ->
            val key = l.artist to l.title
            songMs[key] = (songMs[key] ?: 0L) + l.seconds * 1000
        }

        val playsOf = listens.groupingBy { it.artist to it.title }.eachCount()
        val artistPlays = listens.groupingBy { it.artist }.eachCount()
        val artistMs = HashMap<String, Long>()
        songMs.forEach { (key, ms) -> artistMs[key.first] = (artistMs[key.first] ?: 0L) + ms }

        val genreOf = HashMap<String, String>()
        ListenLog.readAll(context).forEach { if (it.genre.isNotEmpty()) genreOf[it.artist] = it.genre }
        val genreMs = HashMap<String, Long>()
        val genrePlays = HashMap<String, Int>()
        artistMs.forEach { (artist, ms) ->
            val g = genreOf[artist] ?: return@forEach
            genreMs[g] = (genreMs[g] ?: 0L) + ms
            genrePlays[g] = (genrePlays[g] ?: 0) + (artistPlays[artist] ?: 0)
        }

        fun <K> rank(map: Map<K, Long>, label: (K) -> String, plays: (K) -> Int, take: Int) =
            map.entries.sortedByDescending { it.value }.take(take).map { RankItem(label(it.key), it.value, plays(it.key)) }

        return PeriodStats(
            totalMs = songMs.values.sum(),
            plays = listens.size,
            artists = rank(artistMs, { it }, { artistPlays[it] ?: 0 }, 10),
            songs = rank(songMs, { it.first + " — " + it.second }, { playsOf[it] ?: 0 }, 10),
            genres = rank(genreMs, { it }, { genrePlays[it] ?: 0 }, 5)
        )
    }

    /** Total de milissegundos ouvidos num ano (para a retrospectiva). */
    fun yearMs(context: Context, year: Int) = compute(context, year * 100 + 1, year * 100 + 12).totalMs

    fun lastDays(context: Context, count: Int): List<DayTime> {
        val snap = ListenTime.snapshot(context)
        val legacy = ListenLog.readAll(context).filter { it.timeMs < snap.since }
        val result = ArrayList<DayTime>()
        for (back in count - 1 downTo 0) {
            val start = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -back)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val key = start.get(Calendar.YEAR) * 10000 + (start.get(Calendar.MONTH) + 1) * 100 + start.get(Calendar.DAY_OF_MONTH)
            val end = start.timeInMillis + 24L * 3600 * 1000
            val old = legacy.filter { it.timeMs in start.timeInMillis until end }.sumOf { it.seconds * 1000 }
            result += DayTime(start.timeInMillis, (snap.days[key] ?: 0L) + old)
        }
        return result
    }
}
