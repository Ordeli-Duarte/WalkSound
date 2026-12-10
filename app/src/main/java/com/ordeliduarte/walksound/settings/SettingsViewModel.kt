package com.ordeliduarte.walksound.settings

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ordeliduarte.walksound.ui.DefaultAccent
import com.ordeliduarte.walksound.ui.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Preferências do usuário: tema, cor de destaque, idioma e perfil (guardados só no aparelho). */
class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val photoFile = File(app.filesDir, "profile.jpg")

    var themeMode by mutableStateOf(ThemeMode.from(prefs.getString("theme", null)))
        private set
    var accent by mutableStateOf(Color(prefs.getInt("accent", DefaultAccent.toArgb())))
        private set
    /** Cor de fundo escolhida (null = automática, conforme o tema). */
    var background by mutableStateOf<Color?>(
        if (prefs.getBoolean("bg_enabled", false)) Color(prefs.getInt("bg_color", 0)) else null
    )
        private set
    var language by mutableStateOf(prefs.getString("language", "system") ?: "system")
        private set
    var profileName by mutableStateOf(prefs.getString("name", "") ?: "")
        private set
    var photoVersion by mutableIntStateOf(prefs.getInt("photo_version", 0))
        private set

    /** Bloqueio do app com digital, rosto ou PIN do celular. */
    var appLock by mutableStateOf(prefs.getBoolean("app_lock", false))
        private set

    /** O app abre bloqueado quando o bloqueio está ligado. */
    var locked by mutableStateOf(prefs.getBoolean("app_lock", false))
        private set

    private var stoppedAt = 0L

    fun updateAppLock(enabled: Boolean) {
        appLock = enabled
        prefs.edit().putBoolean("app_lock", enabled).apply()
        if (!enabled) locked = false
    }

    fun markUnlocked() {
        locked = false
    }

    fun onAppStopped() {
        stoppedAt = SystemClock.elapsedRealtime()
    }

    /** Ao voltar para o app depois de mais de 30 segundos fora, bloqueia de novo. */
    fun onAppStarted() {
        if (appLock && stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > LOCK_DELAY_MS) {
            locked = true
        }
    }

    val hasPhoto: Boolean get() = photoVersion > 0 && photoFile.exists()

    fun setTheme(mode: ThemeMode) {
        themeMode = mode
        prefs.edit().putString("theme", mode.key).apply()
    }

    fun updateAccent(color: Color) {
        accent = color
        prefs.edit().putInt("accent", color.toArgb()).apply()
    }

    /** Escolhe a cor de fundo (null volta ao automático). */
    fun updateBackground(color: Color?) {
        background = color
        prefs.edit()
            .putBoolean("bg_enabled", color != null)
            .putInt("bg_color", color?.toArgb() ?: 0)
            .apply()
    }

    /** Relê as configurações salvas (usado depois de restaurar um backup). */
    fun reload() {
        themeMode = ThemeMode.from(prefs.getString("theme", null))
        accent = Color(prefs.getInt("accent", DefaultAccent.toArgb()))
        background = if (prefs.getBoolean("bg_enabled", false)) Color(prefs.getInt("bg_color", 0)) else null
        language = prefs.getString("language", "system") ?: "system"
        profileName = prefs.getString("name", "") ?: ""
    }

    /** O idioma é aplicado pela tela (recreate) logo depois de salvar. */
    fun updateLanguage(code: String) {
        language = code
        prefs.edit().putString("language", code).apply()
    }

    fun setName(name: String) {
        profileName = name.trim()
        prefs.edit().putString("name", profileName).apply()
    }

    /** Copia a foto escolhida, recortada em quadrado e reduzida, para dentro do app. */
    fun setPhoto(uri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                try {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2

                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bitmap = context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    } ?: return@withContext false

                    val rotation = context.contentResolver.openInputStream(uri)?.use {
                        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                            else -> 0f
                        }
                    } ?: 0f

                    val size = minOf(bitmap.width, bitmap.height)
                    val matrix = Matrix().apply { postRotate(rotation) }
                    val square = Bitmap.createBitmap(
                        bitmap, (bitmap.width - size) / 2, (bitmap.height - size) / 2, size, size, matrix, true
                    )
                    FileOutputStream(photoFile).use { square.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    true
                } catch (e: Exception) {
                    false
                }
            }
            if (saved) {
                photoVersion += 1
                prefs.edit().putInt("photo_version", photoVersion).apply()
            }
        }
    }

    companion object {
        const val PREFS = "settings"
        private const val LOCK_DELAY_MS = 30_000L
    }
}
