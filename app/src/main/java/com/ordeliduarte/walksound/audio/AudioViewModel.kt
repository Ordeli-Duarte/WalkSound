package com.ordeliduarte.walksound.audio

import android.app.Application
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ordeliduarte.walksound.data.PlaybackPrefs
import kotlinx.coroutines.launch

/** Estado do equalizador e das saídas de áudio (alto-falante, fones, Bluetooth...). */
class AudioViewModel(app: Application) : AndroidViewModel(app) {

    init {
        PlaybackPrefs.init(app)
    }

    var normalize by mutableStateOf(PlaybackPrefs.normalize)
        private set
    var smartQueue by mutableStateOf(PlaybackPrefs.smartQueue)
        private set
    var fadeSeconds by mutableIntStateOf(PlaybackPrefs.fadeSeconds)
        private set

    var eq by mutableStateOf(EqUi())
        private set
    var outputs by mutableStateOf<List<AudioDeviceInfo>>(emptyList())
        private set
    var selectedOutputId by mutableIntStateOf(-1)
        private set

    private val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    // Atualiza a lista sozinho quando um fone é conectado ou desconectado
    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refreshOutputs()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refreshOutputs()
    }

    init {
        AudioEffects.init(app)
        eq = AudioEffects.ui.value
        viewModelScope.launch { AudioEffects.ui.collect { eq = it } }
        audioManager.registerAudioDeviceCallback(callback, null)
        refreshOutputs()
    }

    private fun refreshOutputs() {
        val list = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type in SUPPORTED_TYPES }
        outputs = list
        if (selectedOutputId != -1 && list.none { it.id == selectedOutputId }) {
            // O aparelho escolhido foi desconectado: volta para o automático
            selectedOutputId = -1
            AudioEffects.setOutput(null)
        }
    }

    fun selectOutput(device: AudioDeviceInfo?) {
        AudioEffects.setOutput(device)
        selectedOutputId = device?.id ?: -1
    }

    fun updateNormalize(value: Boolean) {
        PlaybackPrefs.normalize = value
        normalize = value
    }

    fun updateSmartQueue(value: Boolean) {
        PlaybackPrefs.smartQueue = value
        smartQueue = value
    }

    fun updateFade(seconds: Int) {
        PlaybackPrefs.fadeSeconds = seconds
        fadeSeconds = seconds
    }

    /** Relê as opções salvas (usado depois de restaurar um backup). */
    fun reload() {
        normalize = PlaybackPrefs.normalize
        smartQueue = PlaybackPrefs.smartQueue
        fadeSeconds = PlaybackPrefs.fadeSeconds
        AudioEffects.reload()
    }

    fun setEqEnabled(enabled: Boolean) = AudioEffects.setEnabled(enabled)

    fun setEqBand(index: Int, levelMb: Int) = AudioEffects.setBand(index, levelMb)

    fun applyEqPreset(preset: EqPreset) = AudioEffects.applyPreset(preset)

    fun resetEq() = AudioEffects.reset()

    override fun onCleared() {
        audioManager.unregisterAudioDeviceCallback(callback)
        super.onCleared()
    }

    companion object {
        private val SUPPORTED_TYPES = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER
        )
    }
}
