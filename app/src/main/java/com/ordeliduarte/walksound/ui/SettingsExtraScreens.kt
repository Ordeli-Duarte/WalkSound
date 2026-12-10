package com.ordeliduarte.walksound.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.audio.AudioViewModel
import com.ordeliduarte.walksound.chat.ChatViewModel
import com.ordeliduarte.walksound.data.BackupManager
import com.ordeliduarte.walksound.player.PlayerViewModel
import com.ordeliduarte.walksound.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun ToggleRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = dim())
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Normalização de volume, fila inteligente e transição suave entre músicas. */
@Composable
fun PlaybackPage(audio: AudioViewModel, onBack: () -> Unit) {
    PageFrame(stringResource(R.string.settings_playback), onBack) {
        SettingsCard {
            ToggleRow(
                stringResource(R.string.pb_normalize),
                stringResource(R.string.pb_normalize_desc),
                audio.normalize,
                audio::updateNormalize
            )
        }
        SettingsCard {
            ToggleRow(
                stringResource(R.string.pb_smart),
                stringResource(R.string.pb_smart_desc),
                audio.smartQueue,
                audio::updateSmartQueue
            )
        }
        SettingsCard {
            Text(stringResource(R.string.pb_fade), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.pb_fade_desc), style = MaterialTheme.typography.bodySmall, color = dim())
            Spacer(Modifier.height(8.dp))
            listOf(0, 3, 6, 10).forEach { seconds ->
                OptionRow(
                    selected = audio.fadeSeconds == seconds,
                    label = if (seconds == 0) {
                        stringResource(R.string.pb_fade_off)
                    } else {
                        stringResource(R.string.pb_fade_seconds, seconds)
                    }
                ) { audio.updateFade(seconds) }
            }
        }
    }
}

/** Backup e restauração das playlists, histórico e configurações num arquivo. */
@Composable
fun BackupPage(vm: PlayerViewModel, settings: SettingsViewModel, audio: AudioViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    var pendingRestore by remember { mutableStateOf<String?>(null) }

    val savedMessage = stringResource(R.string.backup_done)
    val restoredMessage = stringResource(R.string.backup_restored)
    val failedMessage = stringResource(R.string.backup_failed)

    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(BackupManager.export(context).toByteArray())
                        } != null
                    } catch (e: Exception) {
                        false
                    }
                }
                Toast.makeText(context, if (ok) savedMessage else failedMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    } catch (e: Exception) {
                        null
                    }
                }
                if (text == null) {
                    Toast.makeText(context, failedMessage, Toast.LENGTH_SHORT).show()
                } else {
                    pendingRestore = text
                }
            }
        }
    }

    PageFrame(stringResource(R.string.settings_backup), onBack) {
        SettingsCard {
            Text(stringResource(R.string.backup_desc), style = MaterialTheme.typography.bodyMedium, color = dim())
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { createLauncher.launch("WalkSound-backup.json") },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.backup_create)) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { openLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.backup_restore)) }
        }
    }

    pendingRestore?.let { text ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.backup_confirm_title)) },
            text = { Text(stringResource(R.string.backup_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    if (BackupManager.restore(context, text)) {
                        settings.reload()
                        audio.reload()
                        vm.reloadFromStore()
                        Toast.makeText(context, restoredMessage, Toast.LENGTH_SHORT).show()
                        activity?.recreate()
                    } else {
                        Toast.makeText(context, failedMessage, Toast.LENGTH_SHORT).show()
                    }
                }) { Text(stringResource(R.string.backup_restore)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

/** Privacidade e segurança: bloqueio do app, termos, e os direitos sobre os seus dados (LGPD). */
@Composable
fun PrivacyPage(chat: ChatViewModel, settings: SettingsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var legal by remember { mutableStateOf<LegalKind?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmRotate by remember { mutableStateOf(false) }

    val exportedMessage = stringResource(R.string.privacy_exported)
    val deletedMessage = stringResource(R.string.privacy_deleted)
    val lockMessage = stringResource(R.string.privacy_lock_unavailable)
    val errorMessage = stringResource(R.string.chat_error)
    val copiedMessage = stringResource(R.string.chat_copied)
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val text = chat.exportData()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                    }
                    Toast.makeText(context, exportedMessage, Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    PageFrame(stringResource(R.string.settings_privacy), onBack) {
        SettingsCard {
            ToggleRow(
                stringResource(R.string.privacy_app_lock),
                stringResource(R.string.privacy_app_lock_desc),
                settings.appLock
            ) { enabled ->
                if (enabled && !AppLock.isAvailable(context)) {
                    Toast.makeText(context, lockMessage, Toast.LENGTH_LONG).show()
                } else {
                    settings.updateAppLock(enabled)
                }
            }
        }

        SettingsCard {
            Text(stringResource(R.string.privacy_data_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.privacy_data_text), style = MaterialTheme.typography.bodySmall, color = dim())
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { legal = LegalKind.Terms }) { Text(stringResource(R.string.privacy_terms)) }
            TextButton(onClick = { legal = LegalKind.Policy }) { Text(stringResource(R.string.privacy_policy)) }
        }

        val id = chat.myId
        if (chat.available && id != null) {
            SettingsCard {
                Text(stringResource(R.string.chat_my_id), style = MaterialTheme.typography.labelMedium)
                Text(
                    com.ordeliduarte.walksound.chat.Crypto.formatId(id),
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { exportLauncher.launch("WalkSound-meus-dados.json") },
                    enabled = !chat.busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.privacy_export)) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { confirmRotate = true },
                    enabled = !chat.busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.privacy_rotate)) }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { confirmDelete = true },
                    enabled = !chat.busy,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.privacy_delete)) }
            }
        }
    }

    legal?.let { LegalDialog(kind = it, onClose = { legal = null }) }

    if (confirmRotate) {
        AlertDialog(
            onDismissRequest = { confirmRotate = false },
            title = { Text(stringResource(R.string.privacy_rotate)) },
            text = { Text(stringResource(R.string.privacy_rotate_done)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRotate = false
                    chat.rotateKey()
                }) { Text(stringResource(R.string.privacy_rotate)) }
            },
            dismissButton = { TextButton(onClick = { confirmRotate = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.privacy_delete_title)) },
            text = { Text(stringResource(R.string.privacy_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    chat.deleteAccount {
                        Toast.makeText(context, deletedMessage, Toast.LENGTH_SHORT).show()
                    }
                }) { Text(stringResource(R.string.privacy_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    // Chave nova criada pela troca: aparece uma vez
    chat.newAccessKey?.let { newKey ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.chat_key_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.privacy_rotate_done), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        newKey,
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                    TextButton(onClick = {
                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(newKey))
                        Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.chat_copy)) }
                }
            },
            confirmButton = { TextButton(onClick = chat::keySaved) { Text(stringResource(R.string.chat_key_saved)) } }
        )
    }
}
