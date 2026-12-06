package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Cor de destaque padrão. Mais tarde será escolhida em Configurações > Personalização. */
val DefaultAccent = Color(0xFF6C5CE7)

/** Tema escuro AMOLED (preto de verdade) com cor de destaque independente do fundo. */
@Composable
fun WalkSoundTheme(
    accent: Color = DefaultAccent,
    background: Color = Color.Black,
    content: @Composable () -> Unit
) {
    val colors = darkColorScheme(
        primary = accent,
        onPrimary = Color.White,
        background = background,
        surface = background,
        onBackground = Color.White,
        onSurface = Color.White
    )
    MaterialTheme(colorScheme = colors, content = content)
}

/** Pontinho que marca as músicas disponíveis offline. Usa a cor de destaque. */
@Composable
fun OfflineDot(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
    )
}
