package com.ordeliduarte.walksound.data

import android.content.Context
import java.io.File
import java.util.Calendar

/** Tempo ouvido de uma música num mês ([month] = AAAAMM), em milissegundos. */
data class SongTime(val month: Int, val artist: String, val title: String, val ms: Long)

/** Cópia do que está guardado: [since] é quando a contagem exata começou (antes disso só há estimativa). */
class ListenSnapshot(val since: Long, val songs: List<SongTime>, val days: Map<Int, Long>)

/**
 * Contador leve do tempo realmente ouvido, até o milissegundo. Um único TXT em files/wrapped
 * (que "Limpar cache" não apaga), com uma linha por música e mês, e uma por dia:
 *   T <início>            S <AAAAMM> <artista> <música> <ms>            D <AAAAMMDD> <ms>
 * Fica na memória e só é regravado de vez em quando (troca segura: arquivo temporário + renomear).
 */
object ListenTime {
    private var loaded = false
    private var since = 0L
    private val songs = HashMap<String, Long>() // "AAAAMM\tartista\tmúsica" -> ms
    private val days = HashMap<Int, Long>()
    private var dirty = false
    private var lastWrite = 0L

    private fun file(context: Context) = File(File(context.filesDir, "wrapped").apply { mkdirs() }, "listen-time.txt")

    private fun clean(text: String) = text.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    private fun ymd(now: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = now }
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    private fun load(context: Context) {
        if (loaded) return
        loaded = true
        val f = file(context)
        if (!f.exists()) return
        try {
            f.forEachLine { line ->
                val p = line.split('\t')
                when (p.firstOrNull()) {
                    "T" -> since = p.getOrNull(1)?.toLongOrNull() ?: 0L
                    "S" -> if (p.size >= 5) {
                        val ms = p[4].toLongOrNull() ?: return@forEachLine
                        songs[p[1] + "\t" + p[2] + "\t" + p[3]] = ms
                    }
                    "D" -> if (p.size >= 3) {
                        val key = p[1].toIntOrNull() ?: return@forEachLine
                        days[key] = p[2].toLongOrNull() ?: return@forEachLine
                    }
                }
            }
        } catch (e: Exception) {
            // arquivo ilegível: segue com o que deu para ler
        }
    }

    /** Soma [ms] ouvidos de uma música agora. Regrava o arquivo no máximo a cada ~20 segundos. */
    @Synchronized
    fun add(context: Context, artist: String, title: String, ms: Long, now: Long = System.currentTimeMillis()) {
        if (ms <= 0) return
        load(context)
        if (since == 0L) since = now
        val day = ymd(now)
        val key = (day / 100).toString() + "\t" + clean(artist) + "\t" + clean(title)
        songs[key] = (songs[key] ?: 0L) + ms
        days[day] = (days[day] ?: 0L) + ms
        dirty = true
        if (now - lastWrite > 20_000) write(context, now)
    }

    /** Grava agora, se houver algo novo (ao pausar, trocar de música ou fechar o serviço). */
    @Synchronized
    fun flush(context: Context) {
        if (dirty) write(context, System.currentTimeMillis())
    }

    private fun write(context: Context, now: Long) {
        try {
            val f = file(context)
            val temp = File(f.path + ".tmp")
            val text = StringBuilder()
            text.append("T\t").append(since).append('\n')
            songs.forEach { (key, ms) -> text.append("S\t").append(key).append('\t').append(ms).append('\n') }
            days.forEach { (day, ms) -> text.append("D\t").append(day).append('\t').append(ms).append('\n') }
            temp.writeText(text.toString())
            if (!temp.renameTo(f)) {
                f.writeText(text.toString())
                temp.delete()
            }
            dirty = false
            lastWrite = now
        } catch (e: Exception) {
            // tenta de novo na próxima gravação
        }
    }

    @Synchronized
    fun snapshot(context: Context): ListenSnapshot {
        load(context)
        val list = songs.map { (key, ms) ->
            val p = key.split('\t')
            SongTime(p[0].toIntOrNull() ?: 0, p.getOrElse(1) { "" }, p.getOrElse(2) { "" }, ms)
        }
        return ListenSnapshot(if (since == 0L) Long.MAX_VALUE else since, list, HashMap(days))
    }
}
