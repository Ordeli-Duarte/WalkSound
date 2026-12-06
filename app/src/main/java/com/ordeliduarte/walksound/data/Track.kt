package com.ordeliduarte.walksound.data

/** Uma música encontrada na busca. */
data class Track(
    val url: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnail: String?
)
