package com.ordeliduarte.walksound.ui

import com.ordeliduarte.walksound.chat.ChatSummary
import com.ordeliduarte.walksound.data.AlbumItem

/** Telas de detalhe que abrem por cima das abas (com botão voltar). */
sealed interface Detail {
    data class PlaylistPage(val id: String) : Detail
    data object Downloaded : Detail
    data class Artist(val name: String) : Detail
    data class Album(val item: AlbumItem) : Detail
    data class Chat(val summary: ChatSummary) : Detail
}
