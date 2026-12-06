package com.ordeliduarte.walksound.ui

/** 187000 -> "3:07" */
fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = (total % 60).toString().padStart(2, '0')
    return "$minutes:$seconds"
}
