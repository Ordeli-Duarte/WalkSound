package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ordeliduarte.walksound.R

enum class LegalKind { Terms, Policy }

/** Mostra o texto completo dos Termos de Uso ou da Política de Privacidade (português ou inglês). */
@Composable
fun LegalDialog(kind: LegalKind, onClose: () -> Unit) {
    val context = LocalContext.current
    val language = context.resources.configuration.locales[0].language
    val fileName = (if (kind == LegalKind.Terms) "terms" else "privacy") + "_" + (if (language == "pt") "pt" else "en") + ".txt"
    val text = remember(fileName) {
        try {
            context.assets.open("legal/$fileName").bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            ""
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.player_close))
                    }
                    Text(
                        stringResource(if (kind == LegalKind.Terms) R.string.privacy_terms else R.string.privacy_policy),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

/**
 * Tela de aceite dos Termos de Uso e da Política de Privacidade.
 * [updateWarning] = true quando aparece porque o usuário escolheu não atualizar o app.
 */
@Composable
fun ConsentDialog(
    updateWarning: Boolean,
    cancelLabel: String,
    onAccept: () -> Unit,
    onCancel: () -> Unit,
    dismissible: Boolean,
    onUpdateNow: (() -> Unit)? = null
) {
    var accepted by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf<LegalKind?>(null) }

    Dialog(
        onDismissRequest = { if (dismissible) onCancel() },
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
            ) {
                Text(stringResource(R.string.terms_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))

                if (updateWarning) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            stringResource(R.string.terms_update_warning),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }

                Text(stringResource(R.string.terms_summary), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))

                TextButton(onClick = { reading = LegalKind.Terms }) { Text(stringResource(R.string.privacy_terms)) }
                TextButton(onClick = { reading = LegalKind.Policy }) { Text(stringResource(R.string.privacy_policy)) }
                Spacer(Modifier.height(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = accepted, onCheckedChange = { accepted = it })
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.terms_accept_check), style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(16.dp))

                Button(onClick = onAccept, enabled = accepted, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.terms_accept))
                }
                if (onUpdateNow != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onUpdateNow, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.update_now))
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(cancelLabel) }
            }
        }
    }

    reading?.let { LegalDialog(kind = it, onClose = { reading = null }) }
}
