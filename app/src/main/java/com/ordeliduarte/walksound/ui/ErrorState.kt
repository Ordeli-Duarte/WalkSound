package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R

/**
 * Tela de erro com ilustração, mensagem e botão de tentar de novo.
 * A ilustração é o arquivo res/drawable-nodpi/offline_art.png (traço preto em fundo branco):
 * o preto vira a cor de destaque escolhida em Aparência e o branco fica transparente.
 */
@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val artId = remember { context.resources.getIdentifier("offline_art", "drawable", context.packageName) }
    val accent = MaterialTheme.colorScheme.primary

    Column(
        modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
    ) {
        if (artId != 0) {
            // cor = destaque; opacidade = quão escuro era o pixel
            val tint = ColorMatrix(
                floatArrayOf(
                    0f, 0f, 0f, 0f, accent.red * 255f,
                    0f, 0f, 0f, 0f, accent.green * 255f,
                    0f, 0f, 0f, 0f, accent.blue * 255f,
                    -0.2126f, -0.7152f, -0.0722f, 0f, 255f
                )
            )
            Image(
                painter = painterResource(artId),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.colorMatrix(tint),
                modifier = Modifier.heightIn(max = 220.dp).widthIn(max = 280.dp)
            )
        } else {
            Icon(Icons.Default.WifiOff, contentDescription = null, tint = accent, modifier = Modifier.size(72.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            message,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text(stringResource(R.string.search_retry)) }
    }
}
