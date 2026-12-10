package com.ordeliduarte.walksound.update

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ordeliduarte.walksound.BuildConfig
import com.ordeliduarte.walksound.data.PrivacyPrefs
import com.ordeliduarte.walksound.data.UpdateInfo
import com.ordeliduarte.walksound.data.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface UpdateState {
    data object Idle : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val done: Long, val total: Long) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(val info: UpdateInfo) : UpdateState

    /** O usuário escolheu não atualizar: precisa aceitar os termos (se ainda não aceitou para esta versão). */
    data class Declined(val info: UpdateInfo) : UpdateState
}

/** Verifica atualização ao abrir o app e conduz o download. Atualizar nunca é obrigatório. */
class UpdateViewModel(app: Application) : AndroidViewModel(app) {

    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    private var checked = false

    init {
        PrivacyPrefs.init(app)
    }

    /** Chamado uma vez por abertura do app. */
    fun checkOnStart() {
        if (checked) return
        checked = true
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                try {
                    Updater.check(BuildConfig.VERSION_NAME)
                } catch (e: Exception) {
                    null // sem internet ou limite do GitHub: segue sem avisar
                }
            }
            if (info != null) state = UpdateState.Available(info)
        }
    }

    private fun currentInfo(): UpdateInfo? = when (val s = state) {
        is UpdateState.Available -> s.info
        is UpdateState.Failed -> s.info
        is UpdateState.Declined -> s.info
        is UpdateState.Downloading -> s.info
        is UpdateState.Ready -> s.info
        UpdateState.Idle -> null
    }

    fun startDownload() {
        val info = currentInfo() ?: return
        state = UpdateState.Downloading(info, 0L, info.size)
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    Updater.download(getApplication<Application>(), info) { done, total ->
                        state = UpdateState.Downloading(info, done, total)
                    }
                }
                state = UpdateState.Ready(info, file)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = UpdateState.Failed(info)
            }
        }
    }

    /** "Agora não". Se o usuário ainda não confirmou os termos para esta versão, a tela de termos aparece. */
    fun decline() {
        val info = currentInfo() ?: return
        state = if (PrivacyPrefs.updateAcknowledged(info.version)) UpdateState.Idle else UpdateState.Declined(info)
    }

    /** Termos aceitos depois de recusar a atualização. */
    fun acceptedTermsAfterDecline() {
        val info = currentInfo() ?: return
        PrivacyPrefs.accept(info.version)
        state = UpdateState.Idle
    }

    fun dismiss() {
        state = UpdateState.Idle
    }
}
