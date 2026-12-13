package com.ordeliduarte.walksound.data

/** Uma música encontrada na busca. */
data class Track(
    val url: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnail: String?
)

/** ID do vídeo: a mesma música tem links diferentes no YouTube e no YouTube Music. */
fun songKey(url: String): String =
    Regex("(?:[?&]v=|youtu\\.be/|/shorts/)([\\w-]{11})").find(url)?.groupValues?.get(1) ?: url

fun List<Track>.containsSong(url: String): Boolean {
    val key = songKey(url)
    return any { songKey(it.url) == key }
}

/** Uma playlist montada pelo app a partir do seu gosto. */
data class Mix(
    val artist: String,
    val tracks: List<Track>
)
