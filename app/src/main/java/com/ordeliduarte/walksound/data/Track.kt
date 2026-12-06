package com.ordeliduarte.walksound.data

/** Uma música encontrada na busca. */
data class Track(
    val url: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnail: String?
)

/** Uma playlist montada pelo app a partir do seu gosto. */
data class Mix(
    val artist: String,
    val tracks: List<Track>
)
