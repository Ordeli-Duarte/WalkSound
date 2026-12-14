package com.ordeliduarte.walksound

import com.ordeliduarte.walksound.chat.ChatAlerts
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.ordeliduarte.walksound.audio.AudioViewModel
import com.ordeliduarte.walksound.chat.ChatViewModel
import com.ordeliduarte.walksound.player.PlayerViewModel
import com.ordeliduarte.walksound.settings.SettingsViewModel
import com.ordeliduarte.walksound.ui.AppLock
import com.ordeliduarte.walksound.ui.WalkSoundApp
import com.ordeliduarte.walksound.update.UpdateViewModel
import java.util.Locale

class MainActivity : FragmentActivity() {

    private val vm: PlayerViewModel by viewModels()
    private val settingsVm: SettingsViewModel by viewModels()
    private val audioVm: AudioViewModel by viewModels()
    private val chatVm: ChatViewModel by viewModels()
    private val updateVm: UpdateViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val pickImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) settingsVm.setPhoto(uri)
        }

    /**
     * Idioma: "system" usa o idioma do aparelho (se o app o suportar; senão, inglês dos EUA).
     * Qualquer outro valor é a escolha feita em Configurações > Aparência.
     */
    override fun attachBaseContext(newBase: Context) {
        val code = newBase.getSharedPreferences(SettingsViewModel.PREFS, MODE_PRIVATE)
            .getString("language", "system") ?: "system"
        if (code == "system") {
            super.attachBaseContext(newBase)
            return
        }
        val locale = when (code) {
            "en" -> Locale("en", "US")
            "pt" -> Locale("pt", "BR")
            else -> Locale(code)
        }
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onStart() {
        super.onStart()
        ChatAlerts.visible = true
        chatVm.onVisible()
    }

    override fun onStop() {
        ChatAlerts.visible = false
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Android 13+: sem esta permissão a notificação de reprodução não aparece
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            WalkSoundApp(
                vm = vm,
                settings = settingsVm,
                audio = audioVm,
                chat = chatVm,
                update = updateVm,
                onPickPhoto = {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onUnlock = ::promptUnlock,
                onExit = { finishAffinity() }
            )
        }
    }

    /** Pede digital, rosto ou PIN do celular para desbloquear o app. */
    private fun promptUnlock() {
        if (!AppLock.isAvailable(this)) {
            // Sem bloqueio de tela no celular não há como pedir senha: não trava o usuário para fora
            settingsVm.markUnlocked()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    settingsVm.markUnlocked()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.lock_title))
            .setAllowedAuthenticators(AppLock.authenticators())
            .build()
        prompt.authenticate(info)
    }

    override fun onStart() {
        super.onStart()
        vm.setVisible(true)
        settingsVm.onAppStarted()
    }

    override fun onStop() {
        vm.setVisible(false)
        settingsVm.onAppStopped()
        super.onStop()
    }
}
