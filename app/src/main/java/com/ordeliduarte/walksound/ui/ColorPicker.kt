package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** "#RRGGBB" */
fun Color.toHex(): String = String.format("#%06X", toArgb() and 0xFFFFFF)

/** Aceita "#RRGGBB", "RRGGBB", "#RGB" ou "RGB". Devolve null se não for uma cor válida. */
fun parseHexColor(text: String): Color? {
    var digits = text.trim().removePrefix("#")
    if (digits.length == 3) digits = digits.map { "$it$it" }.joinToString("")
    if (digits.length != 6) return null
    return try {
        Color(android.graphics.Color.parseColor("#$digits"))
    } catch (e: IllegalArgumentException) {
        null
    }
}

private fun hsvColor(hue: Float, saturation: Float, value: Float): Color =
    Color(android.graphics.Color.HSVToColor(floatArrayOf(hue.coerceIn(0f, 360f), saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f))))

/** Roda de cores: o ângulo é o tom e a distância do centro é a saturação. */
@Composable
private fun ColorWheel(
    hue: Float,
    saturation: Float,
    value: Float,
    onChange: (hue: Float, saturation: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val callback = rememberUpdatedState(onChange)
    val selected = hsvColor(hue, saturation, value)

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull() ?: continue
                    if (change.pressed) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val radius = min(size.width, size.height) / 2f
                        val dx = change.position.x - cx
                        val dy = change.position.y - cy
                        val distance = sqrt(dx * dx + dy * dy)
                        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                        if (angle < 0f) angle += 360f
                        callback.value(angle, (distance / radius).coerceIn(0f, 1f))
                        change.consume()
                    }
                }
            }
        }
    ) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            brush = Brush.sweepGradient(
                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                center = center
            ),
            radius = radius,
            center = center
        )
        drawCircle(
            brush = Brush.radialGradient(listOf(Color.White, Color.Transparent), center = center, radius = radius),
            radius = radius,
            center = center
        )
        // O brilho escurece a roda inteira
        drawCircle(color = Color.Black.copy(alpha = 1f - value), radius = radius, center = center)

        val angle = Math.toRadians(hue.toDouble())
        val distance = saturation * radius
        val point = Offset(
            center.x + (cos(angle) * distance).toFloat(),
            center.y + (sin(angle) * distance).toFloat()
        )
        drawCircle(Color.White, radius = 12.dp.toPx(), center = point, style = Stroke(width = 3.dp.toPx()))
        drawCircle(selected, radius = 9.dp.toPx(), center = point)
    }
}

/**
 * Escolhe qualquer cor: roda de cores + brilho + código hexadecimal. A roda e o código se
 * atualizam juntos, ao vivo; dá para digitar ou colar um código pronto (ex.: #FF8800).
 *
 * [preview] recebe a cor escolhida e devolve (fundo, cartão, destaque) para a prévia 60-30-10.
 */
@Composable
fun ColorPickerDialog(
    initial: Color,
    preview: (Color) -> Triple<Color, Color, Color>,
    onDismiss: () -> Unit,
    onConfirm: (Color) -> Unit
) {
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var saturation by remember { mutableFloatStateOf(start[1]) }
    var value by remember { mutableFloatStateOf(start[2]) }
    var hexText by remember { mutableStateOf(initial.toHex()) }
    val color = hsvColor(hue, saturation, value)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.picker_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ColorWheel(
                    hue = hue,
                    saturation = saturation,
                    value = value,
                    onChange = { h, s ->
                        hue = h
                        saturation = s
                        hexText = hsvColor(h, s, value).toHex()
                    },
                    modifier = Modifier.size(220.dp)
                )
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = value,
                    onValueChange = {
                        value = it
                        hexText = hsvColor(hue, saturation, it).toHex()
                    },
                    valueRange = 0f..1f
                )
                Spacer(Modifier.height(4.dp))

                // Código hexadecimal: muda com a roda e também aceita digitar ou colar
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { input ->
                        val digits = input.filter { it in '0'..'9' || it.uppercaseChar() in 'A'..'F' }.uppercase().take(6)
                        hexText = "#$digits"
                        parseHexColor(digits)?.let { parsed ->
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV(parsed.toArgb(), hsv)
                            hue = hsv[0]
                            saturation = hsv[1]
                            value = hsv[2]
                        }
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.picker_hex)) },
                    leadingIcon = {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(color))
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Prévia da paleta 60-30-10
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.picker_preview),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                val (background, card, accent) = preview(color)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(background)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(card)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(accent))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Box(Modifier.width(110.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.9f)))
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.width(70.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.4f)))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.palette_rule),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(color) }) { Text(stringResource(R.string.picker_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
