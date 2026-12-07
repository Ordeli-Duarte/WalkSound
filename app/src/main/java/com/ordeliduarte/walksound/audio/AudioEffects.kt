package com.ordeliduarte.walksound.audio

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioDeviceInfo
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import androidx.annotation.StringRes
import androidx.media3.exoplayer.ExoPlayer
import com.ordeliduarte.walksound.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.ln
import kotlin.math.roundToInt

/** Predefinições: ganho em dB nas frequências 31, 62, 125, 250, 500, 1k, 2k, 4k, 8k e 16k Hz. */
enum class EqPreset(val key: String, @StringRes val label: Int, val gains: IntArray) {
    Flat("flat", R.string.preset_flat, intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
    BassUp("bass_up", R.string.preset_bass_up, intArrayOf(6, 5, 4, 2, 0, 0, 0, 0, 0, 0)),
    BassDown("bass_down", R.string.preset_bass_down, intArrayOf(-6, -5, -4, -2, 0, 0, 0, 0, 0, 0)),
    TrebleUp("treble_up", R.string.preset_treble_up, intArrayOf(0, 0, 0, 0, 0, 1, 2, 4, 5, 6)),
    TrebleDown("treble_down", R.string.preset_treble_down, intArrayOf(0, 0, 0, 0, 0, -1, -2, -4, -5, -6)),
    Vocal("vocal", R.string.preset_vocal, intArrayOf(-4, -3, -2, 0, 3, 5, 5, 3, 0, -2)),
    Speech("speech", R.string.preset_speech, intArrayOf(-6, -5, -3, 0, 2, 4, 5, 4, 1, -2)),
    Rock("rock", R.string.preset_rock, intArrayOf(5, 4, 3, 1, -1, -1, 1, 3, 4, 5)),
    Pop("pop", R.string.preset_pop, intArrayOf(-1, 1, 3, 4, 3, 0, -1, -1, -2, -2)),
    HipHop("hiphop", R.string.preset_hiphop, intArrayOf(6, 5, 3, 3, 0, -1, 1, 0, 2, 3)),
    Electronic("electronic", R.string.preset_electronic, intArrayOf(5, 4, 1, 0, -2, 2, 1, 3, 4, 5)),
    Classical("classical", R.string.preset_classical, intArrayOf(4, 3, 2, 1, -1, -1, 0, 2, 3, 4)),
    Jazz("jazz", R.string.preset_jazz, intArrayOf(3, 2, 1, 2, -2, -2, 0, 1, 2, 3)),
    Acoustic("acoustic", R.string.preset_acoustic, intArrayOf(4, 4, 3, 1, 2, 2, 3, 3, 3, 2))
}

/** O que a tela do equalizador mostra. Níveis em milibéis (100 = 1 dB). */
data class EqUi(
    val ready: Boolean = false,
    val enabled: Boolean = false,
    val preset: String = "flat",
    val centersHz: List<Int> = emptyList(),
    val minMb: Int = -1500,
    val maxMb: Int = 1500,
    val levelsMb: List<Int> = emptyList()
)

/**
 * Equalizador do aparelho ligado ao player, e escolha da saída de áudio.
 * O serviço de reprodução avisa quando o player está pronto; a tela só lê e escreve aqui.
 */
object AudioEffects {

    private val REFERENCE_HZ = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    private lateinit var prefs: SharedPreferences
    private var equalizer: Equalizer? = null
    private var enhancer: LoudnessEnhancer? = null
    private var pendingBoostMb = 0

    private val _ui = MutableStateFlow(EqUi())
    val ui: StateFlow<EqUi> = _ui

    /** Saída escolhida pelo usuário (null = automática). */
    var preferredDevice: AudioDeviceInfo? = null
        private set

    /** Definido pelo serviço de reprodução. */
    var player: ExoPlayer? = null
        set(value) {
            field = value
            value?.setPreferredAudioDevice(preferredDevice)
        }

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("audio", Context.MODE_PRIVATE)
        loadFromPrefs()
    }

    /** Lê de novo as preferências salvas (usado depois de restaurar um backup). */
    @Synchronized
    fun reload() {
        if (!::prefs.isInitialized) return
        loadFromPrefs()
        applyToHardware()
    }

    private fun loadFromPrefs() {
        val centers = (prefs.getString("eq_centers", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
        if (centers.isNotEmpty()) {
            _ui.value = EqUi(
                ready = true,
                enabled = prefs.getBoolean("eq_enabled", false),
                preset = prefs.getString("eq_preset", "flat") ?: "flat",
                centersHz = centers,
                minMb = prefs.getInt("eq_min", -1500),
                maxMb = prefs.getInt("eq_max", 1500),
                levelsMb = loadLevels(centers.size)
            )
        }
    }

    /** Liga o equalizador à sessão de áudio do player. */
    @Synchronized
    fun attach(context: Context, sessionId: Int) {
        init(context)
        if (sessionId == 0) return
        try {
            equalizer?.release()
            val eq = Equalizer(0, sessionId)
            val bands = eq.numberOfBands.toInt()
            val centers = (0 until bands).map { eq.getCenterFreq(it.toShort()) / 1000 }
            val range = eq.bandLevelRange
            equalizer = eq

            val old = _ui.value
            _ui.value = EqUi(
                ready = true,
                enabled = prefs.getBoolean("eq_enabled", old.enabled),
                preset = prefs.getString("eq_preset", "flat") ?: "flat",
                centersHz = centers,
                minMb = range[0].toInt(),
                maxMb = range[1].toInt(),
                levelsMb = loadLevels(bands)
            )
            prefs.edit()
                .putString("eq_centers", centers.joinToString(","))
                .putInt("eq_min", range[0].toInt())
                .putInt("eq_max", range[1].toInt())
                .apply()
            applyToHardware()
        } catch (e: Exception) {
            equalizer = null
        }
        try {
            enhancer?.release()
            enhancer = LoudnessEnhancer(sessionId)
            applyBoost()
        } catch (e: Exception) {
            enhancer = null
        }
    }

    /** Aumenta o volume de uma música muito baixa (milibéis; 0 desliga). */
    fun setBoostMb(mb: Int) {
        pendingBoostMb = mb.coerceIn(0, 1500)
        applyBoost()
    }

    private fun applyBoost() {
        val e = enhancer ?: return
        try {
            e.setTargetGain(pendingBoostMb)
            e.setEnabled(pendingBoostMb > 0)
        } catch (ex: Exception) {
            // o aparelho recusou: segue sem reforço
        }
    }

    @Synchronized
    fun release() {
        try {
            equalizer?.release()
        } catch (e: Exception) {
            // já liberado
        }
        equalizer = null
        try {
            enhancer?.release()
        } catch (e: Exception) {
            // já liberado
        }
        enhancer = null
    }

    fun setEnabled(enabled: Boolean) {
        _ui.value = _ui.value.copy(enabled = enabled)
        persist()
        applyToHardware()
    }

    fun setBand(index: Int, levelMb: Int) {
        val s = _ui.value
        if (index !in s.levelsMb.indices) return
        val levels = s.levelsMb.toMutableList()
        levels[index] = levelMb.coerceIn(s.minMb, s.maxMb)
        _ui.value = s.copy(levelsMb = levels, preset = "custom")
        persist()
        applyToHardware()
    }

    fun applyPreset(preset: EqPreset) {
        val s = _ui.value
        val levels = s.centersHz.map { hz ->
            (gainAt(preset.gains, hz) * 100f).roundToInt().coerceIn(s.minMb, s.maxMb)
        }
        _ui.value = s.copy(levelsMb = levels, preset = preset.key)
        persist()
        applyToHardware()
    }

    fun reset() = applyPreset(EqPreset.Flat)

    /** Escolhe a saída de áudio (null = automática, o Android decide). */
    fun setOutput(device: AudioDeviceInfo?) {
        preferredDevice = device
        player?.setPreferredAudioDevice(device)
    }

    // ---- Internos ----

    /** Interpola o ganho da predefinição na frequência da banda do aparelho. */
    private fun gainAt(gains: IntArray, hz: Int): Float {
        if (hz <= REFERENCE_HZ.first()) return gains.first().toFloat()
        if (hz >= REFERENCE_HZ.last()) return gains.last().toFloat()
        for (i in 0 until REFERENCE_HZ.size - 1) {
            val low = REFERENCE_HZ[i]
            val high = REFERENCE_HZ[i + 1]
            if (hz in low..high) {
                val t = (ln(hz.toFloat()) - ln(low.toFloat())) / (ln(high.toFloat()) - ln(low.toFloat()))
                return gains[i] + (gains[i + 1] - gains[i]) * t
            }
        }
        return 0f
    }

    private fun loadLevels(bands: Int): List<Int> {
        val saved = (prefs.getString("eq_levels", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
        return if (saved.size == bands) saved else List(bands) { 0 }
    }

    private fun persist() {
        val s = _ui.value
        prefs.edit()
            .putBoolean("eq_enabled", s.enabled)
            .putString("eq_preset", s.preset)
            .putString("eq_levels", s.levelsMb.joinToString(","))
            .apply()
    }

    private fun applyToHardware() {
        val eq = equalizer ?: return
        val s = _ui.value
        try {
            eq.setEnabled(s.enabled)
            s.levelsMb.forEachIndexed { i, mb ->
                eq.setBandLevel(i.toShort(), mb.coerceIn(s.minMb, s.maxMb).toShort())
            }
        } catch (e: Exception) {
            // o aparelho recusou: segue sem equalizar
        }
    }
}
