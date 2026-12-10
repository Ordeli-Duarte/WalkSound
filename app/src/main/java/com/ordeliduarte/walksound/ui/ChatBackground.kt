package com.ordeliduarte.walksound.ui

import androidx.annotation.StringRes
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R

/** Fundos de conversa: cores sólidas, degradês e corações. */
enum class ChatBg(val id: String, @StringRes val label: Int, val colors: List<Color>, val hearts: Boolean = false) {
    Default("default", R.string.chatbg_default, emptyList()),
    Hearts("hearts", R.string.chatbg_hearts, listOf(Color(0xFFFFC1D6), Color(0xFFFF9FBF)), hearts = true),
    Sunset("sunset", R.string.chatbg_sunset, listOf(Color(0xFFFF9A8B), Color(0xFFFF6A88), Color(0xFFFF99AC))),
    Ocean("ocean", R.string.chatbg_ocean, listOf(Color(0xFF00C6FB), Color(0xFF005BEA))),
    Night("night", R.string.chatbg_night, listOf(Color(0xFF0F2027), Color(0xFF2C5364))),
    Pink("pink", R.string.chatbg_pink, listOf(Color(0xFFF8BBD0))),
    Green("green", R.string.chatbg_green, listOf(Color(0xFF134E5E), Color(0xFF71B280))),
    Graphite("graphite", R.string.chatbg_graphite, listOf(Color(0xFF2B2B2E)))
}

fun chatBgFor(id: String?): ChatBg = ChatBg.entries.firstOrNull { it.id == id } ?: ChatBg.Default

/** Desenha o fundo escolhido atrás do conteúdo. */
fun Modifier.chatBackground(id: String?, fallback: Color): Modifier {
    val bg = chatBgFor(id)
    return drawBehind {
        when {
            bg.colors.isEmpty() -> drawRect(fallback)
            bg.colors.size == 1 -> drawRect(bg.colors[0])
            else -> drawRect(Brush.linearGradient(bg.colors, start = Offset.Zero, end = Offset(size.width, size.height)))
        }
        if (bg.hearts) drawHearts()
    }
}

private fun heart(cx: Float, cy: Float, s: Float): Path = Path().apply {
    moveTo(cx, cy + s * 0.35f)
    cubicTo(cx - s, cy - s * 0.3f, cx - s * 0.5f, cy - s * 1.0f, cx, cy - s * 0.4f)
    cubicTo(cx + s * 0.5f, cy - s * 1.0f, cx + s, cy - s * 0.3f, cx, cy + s * 0.35f)
    close()
}

private fun DrawScope.drawHearts() {
    val step = 64.dp.toPx()
    val s = 10.dp.toPx()
    var row = 0
    var y = step / 2
    while (y < size.height + step) {
        var x = if (row % 2 == 0) step / 2 else step
        while (x < size.width + step) {
            drawPath(heart(x, y, s), Color.White.copy(alpha = 0.40f))
            x += step
        }
        y += step * 0.8f
        row++
    }
}
