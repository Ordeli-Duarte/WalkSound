package com.ordeliduarte.walksound.ui

import android.media.AudioDeviceInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.audio.AudioViewModel
import com.ordeliduarte.walksound.audio.EqPreset

@Composable
fun EqualizerPage(audio: AudioViewModel, onBack: () -> Unit) {
    val eq = audio.eq

    PageFrame(stringResource(R.string.settings_equalizer), onBack) {
        if (!eq.ready) {
            SettingsCard { Text(stringResource(R.string.eq_unavailable), color = dim()) }
        } else {
            // Ligar / desligar
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.eq_enable),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = eq.enabled, onCheckedChange = audio::setEqEnabled)
                }
            }

            // Predefinições
            SettingsCard {
                Text(stringResource(R.string.eq_presets), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                EqPreset.entries.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { preset ->
                            FilterChip(
                                selected = eq.preset == preset.key,
                                onClick = { audio.applyEqPreset(preset) },
                                label = {
                                    Text(
                                        stringResource(preset.label),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (eq.preset == "custom") {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.preset_custom),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = audio::resetEq) { Text(stringResource(R.string.eq_reset)) }
            }

            // Bandas
            SettingsCard {
                Text(stringResource(R.string.eq_bands), style = MaterialTheme.typography.titleMedium)
                eq.centersHz.forEachIndexed { i, hz ->
                    val level = eq.levelsMb.getOrElse(i) { 0 }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(frequencyLabel(hz), modifier = Modifier.width(72.dp), color = dim())
                        Slider(
                            value = level.toFloat(),
                            onValueChange = { audio.setEqBand(i, it.toInt()) },
                            valueRange = eq.minMb.toFloat()..eq.maxMb.toFloat(),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            String.format("%+.1f dB", level / 100f),
                            modifier = Modifier.width(64.dp),
                            textAlign = TextAlign.End,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        OutputCard(audio)
    }
}

@Composable
private fun OutputCard(audio: AudioViewModel) {
    SettingsCard {
        Text(stringResource(R.string.output_title), style = MaterialTheme.typography.titleMedium)
        OptionRow(audio.selectedOutputId == -1, stringResource(R.string.output_auto)) {
            audio.selectOutput(null)
        }
        audio.outputs.forEach { device ->
            OptionRow(audio.selectedOutputId == device.id, outputLabel(device)) {
                audio.selectOutput(device)
            }
        }
    }
}

@Composable
private fun outputLabel(device: AudioDeviceInfo): String {
    val type = stringResource(
        when (device.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> R.string.output_speaker
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> R.string.output_wired
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_HEARING_AID -> R.string.output_bluetooth
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> R.string.output_usb
            else -> R.string.output_other
        }
    )
    val name = device.productName?.toString().orEmpty()
    // Para o alto-falante, o nome do produto é só o modelo do aparelho: não repete
    return if (name.isBlank() || device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) type else "$type · $name"
}

private fun frequencyLabel(hz: Int): String =
    if (hz >= 1000) String.format("%.1f kHz", hz / 1000f) else "$hz Hz"
