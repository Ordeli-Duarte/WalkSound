package com.ordeliduarte.walksound.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import kotlin.math.min

/** Modos de tema: acompanha o aparelho, claro, escuro ou preto puro. */
enum class ThemeMode(val key: String) {
    System("system"),
    Light("light"),
    Dark("dark"),
    Black("black");

    companion object {
        fun from(key: String?) = entries.firstOrNull { it.key == key } ?: System
    }
}

/** Cor de destaque padrão. */
val DefaultAccent = Color(0xFF6C5CE7)

/** Cores de destaque disponíveis em Aparência. */
val AccentPalette = listOf(
    Color(0xFF6C5CE7), Color(0xFF2D7FF9), Color(0xFF00A8CC), Color(0xFF1FB86B),
    Color(0xFFF2B705), Color(0xFFF57C00), Color(0xFFE53935), Color(0xFFE91E63),
    Color(0xFFB039D6), Color(0xFF8D6E63), Color(0xFF90A4AE)
)

/** Fundos prontos (só o tom importa; o app ajusta o brilho). */
val BackgroundPalette = listOf(
    Color(0xFF2D5FA8), Color(0xFF6A4BA8), Color(0xFF2E7D5B), Color(0xFF1F7A7A), Color(0xFFA83A3A),
    Color(0xFFB06A25), Color(0xFFA83A78), Color(0xFF7A5C45), Color(0xFF4A5D73), Color(0xFF6B6B6B)
)

/** Tons de superfície: fundo (~60%), cartões e botões (~30%) e o realce (~10%) vem da cor de destaque. */
data class SurfaceTones(val background: Color, val container: Color, val variant: Color)

/** Tons padrão, quando o usuário não escolheu uma cor de fundo. */
fun defaultTones(dark: Boolean, black: Boolean): SurfaceTones = when {
    !dark -> SurfaceTones(Color(0xFFFAFAFA), Color(0xFFEFEFF3), Color(0xFFE6E6EA))
    black -> SurfaceTones(Color.Black, Color(0xFF0D0D0D), Color(0xFF1A1A1A))
    else -> SurfaceTones(Color(0xFF121212), Color(0xFF1C1C1F), Color(0xFF2A2A2E))
}

/**
 * Cria os tons de superfície a partir de QUALQUER cor escolhida. A cor vira só o "tom": o brilho
 * é ajustado (bem escuro no tema escuro, bem claro no claro) e os cartões ficam um pouco mais
 * claros/escuros que o fundo, para dar para ver as diferenças entre os objetos.
 */
fun surfaceTones(seed: Color, dark: Boolean, black: Boolean): SurfaceTones {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    fun tone(lightness: Float, saturationCap: Float) =
        Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], min(hsl[1], saturationCap), lightness)))
    return when {
        !dark -> SurfaceTones(tone(0.965f, 0.55f), tone(0.92f, 0.50f), tone(0.87f, 0.45f))
        black -> SurfaceTones(Color.Black, tone(0.09f, 0.50f), tone(0.15f, 0.50f))
        else -> SurfaceTones(tone(0.08f, 0.55f), tone(0.14f, 0.50f), tone(0.20f, 0.45f))
    }
}

/** Tema escuro de fato? (depende do modo escolhido e, no modo "aparelho", do sistema). */
@Composable
fun isDarkFor(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    else -> true
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Tema do app. A cor de destaque é independente do tema (claro, escuro ou preto puro).
 * No preto puro o fundo é #000000, que apaga os pixels em telas OLED.
 */
@Composable
fun WalkSoundTheme(
    mode: ThemeMode = ThemeMode.System,
    accent: Color = DefaultAccent,
    background: Color? = null,
    content: @Composable () -> Unit
) {
    val dark = isDarkFor(mode)
    val black = mode == ThemeMode.Black
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
    val tones = if (background != null) surfaceTones(background, dark, black) else defaultTones(dark, black)

    // Realce (~10%): a cor de destaque misturada de leve nos cartões (ex.: aba selecionada, chips)
    val accentContainer = lerp(tones.container, accent, 0.30f)

    val colors = if (!dark) {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = Color(0xFF111111),
            secondaryContainer = accentContainer,
            onSecondaryContainer = Color(0xFF111111),
            background = tones.background,
            surface = tones.background,
            onBackground = Color(0xFF111111),
            onSurface = Color(0xFF111111),
            surfaceVariant = tones.variant,
            surfaceContainer = tones.container
        )
    } else {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentContainer,
            onPrimaryContainer = Color.White,
            secondaryContainer = accentContainer,
            onSecondaryContainer = Color.White,
            background = tones.background,
            surface = tones.background,
            onBackground = Color.White,
            onSurface = Color.White,
            surfaceVariant = tones.variant,
            surfaceContainer = tones.container
        )
    }

    // Ícones da barra de status e de navegação acompanham o tema escolhido no app
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
        }
    }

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
