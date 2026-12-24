package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.BuildConfig
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.Updater
import com.ordeliduarte.walksound.update.UpdateState
import com.ordeliduarte.walksound.update.UpdateViewModel

/**
 * Avisa de versão nova ao abrir o app. Atualizar é opcional: se o usuário escolher "Agora não",
 * aparece a tela dos Termos e da Política (com o aviso sobre não atualizar).
 */
@Composable
fun UpdateGate(update: UpdateViewModel, onExit: () -> Unit) {
    val context = LocalContext.current
    var permissionHint by remember { mutableStateOf(false) }

    when (val state = update.state) {
        UpdateState.Idle -> Unit

        is UpdateState.Available -> AlertDialog(
            onDismissRequest = update::decline,
            title = { Text(stringResource(R.string.update_title)) },
            text = {
                Column(Modifier.heightIn(max = dialogMaxHeight()).verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.update_text, state.info.version, BuildConfig.VERSION_NAME))
                    if (state.info.notes.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            state.info.notes.take(700),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            },
            confirmButton = { Button(onClick = update::startDownload) { Text(stringResource(R.string.update_now)) } },
            dismissButton = { TextButton(onClick = update::decline) { Text(stringResource(R.string.update_later)) } }
        )

        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.update_downloading)) },
            text = {
                if (state.total > 0) {
                    LinearProgressIndicator(
                        progress = { (state.done / state.total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {}
        )

        is UpdateState.Ready -> AlertDialog(
            onDismissRequest = update::dismiss,
            title = { Text(stringResource(R.string.update_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.update_ready))
                    if (permissionHint) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.update_permission),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (Updater.canInstall(context)) {
                        Updater.install(context, state.file)
                    } else {
                        permissionHint = true
                        Updater.openInstallPermission(context)
                    }
                }) { Text(stringResource(R.string.update_install)) }
            },
            dismissButton = { TextButton(onClick = update::dismiss) { Text(stringResource(R.string.update_later)) } }
        )

        is UpdateState.Failed -> AlertDialog(
            onDismissRequest = update::dismiss,
            title = { Text(stringResource(R.string.update_title)) },
            text = { Text(stringResource(R.string.update_failed)) },
            confirmButton = { Button(onClick = update::startDownload) { Text(stringResource(R.string.update_now)) } },
            dismissButton = { TextButton(onClick = update::dismiss) { Text(stringResource(R.string.update_later)) } }
        )

        is UpdateState.Declined -> ConsentDialog(
            updateWarning = true,
            cancelLabel = stringResource(R.string.terms_exit),
            onAccept = update::acceptedTermsAfterDecline,
            onCancel = onExit,
            dismissible = false,
            onUpdateNow = update::startDownload
        )
    }
}
