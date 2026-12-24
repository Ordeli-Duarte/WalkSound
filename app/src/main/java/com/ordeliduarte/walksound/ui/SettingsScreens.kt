package com.ordeliduarte.walksound.ui

import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Timeline
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ordeliduarte.walksound.BuildConfig
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.audio.AudioViewModel
import com.ordeliduarte.walksound.chat.ChatViewModel
import com.ordeliduarte.walksound.player.PlayerViewModel
import com.ordeliduarte.walksound.settings.SettingsViewModel

enum class SettingsPage { Main, Profile, Appearance, Equalizer, Downloads, Playback, Backup, Privacy, Stats, Wrapped, About, Help }

private const val GITHUB_USER = "Ordeli-Duarte"
private const val GITHUB_PROFILE = "https://github.com/$GITHUB_USER"
private const val GITHUB_REPO = "$GITHUB_PROFILE/WalkSound"
private const val LICENSE_URL = "$GITHUB_REPO/blob/main/LICENSE"
private const val DISCUSSIONS_PROBLEM = "$GITHUB_REPO/discussions/new?category=q-a"
private const val DISCUSSIONS_IDEAS = "$GITHUB_REPO/discussions/new?category=ideas"

@Composable
fun SettingsHost(
    page: SettingsPage,
    settings: SettingsViewModel,
    vm: PlayerViewModel,
    audio: AudioViewModel,
    chat: ChatViewModel,
    onNavigate: (SettingsPage?) -> Unit,
    onPickPhoto: () -> Unit
) {
    val back = { onNavigate(if (page == SettingsPage.Main) null else SettingsPage.Main) }
    when (page) {
        SettingsPage.Main -> MainPage(settings, onNavigate, back)
        SettingsPage.Profile -> ProfilePage(settings, onPickPhoto, back)
        SettingsPage.Appearance -> AppearancePage(settings, back)
        SettingsPage.Stats -> StatsPage(back)
        SettingsPage.Wrapped -> WrappedPage(back)
        SettingsPage.About -> AboutPage(back)
        SettingsPage.Help -> HelpPage(back)
        SettingsPage.Equalizer -> EqualizerPage(audio, back)
        SettingsPage.Downloads -> DownloadsPage(vm, back)
        SettingsPage.Playback -> PlaybackPage(audio, back)
        SettingsPage.Backup -> BackupPage(vm, settings, audio, back)
        SettingsPage.Privacy -> PrivacyPage(chat, settings, back)
    }
}

// ---------- Estrutura comum ----------

@Composable
internal fun PageFrame(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

@Composable
internal fun SettingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
internal fun dim() = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)

@Composable
internal fun OptionRow(selected: Boolean, label: String, description: String? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = dim())
            }
        }
    }
}

// ---------- Tela principal de configurações ----------

@Composable
private fun MainPage(settings: SettingsViewModel, onNavigate: (SettingsPage?) -> Unit, onBack: () -> Unit) {
    val defaultName = stringResource(R.string.profile_default_name)
    val name = settings.profileName.ifBlank { defaultName }

    PageFrame(stringResource(R.string.settings_title), onBack) {
        Surface(
            onClick = { onNavigate(SettingsPage.Profile) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(settings, 56.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.settings_profile), style = MaterialTheme.typography.bodySmall, color = dim())
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = dim())
            }
        }

        val items = listOf(
            Triple(SettingsPage.Equalizer, Icons.Default.GraphicEq, R.string.settings_equalizer),
            Triple(SettingsPage.Downloads, Icons.Default.Download, R.string.settings_downloads),
            Triple(SettingsPage.Playback, Icons.Default.PlayArrow, R.string.settings_playback),
            Triple(SettingsPage.Appearance, Icons.Default.Palette, R.string.settings_appearance),
            Triple(SettingsPage.Backup, Icons.Default.Backup, R.string.settings_backup),
            Triple(SettingsPage.Privacy, Icons.Default.Lock, R.string.settings_privacy),
            Triple(SettingsPage.Stats, Icons.Default.Timeline, R.string.stats_title),
            Triple(SettingsPage.Wrapped, Icons.Default.BarChart, R.string.wrapped_title),
            Triple(SettingsPage.About, Icons.Default.Info, R.string.settings_about),
            Triple(SettingsPage.Help, Icons.AutoMirrored.Filled.Help, R.string.settings_help)
        )
        items.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (target, icon, label) ->
                    SquareCard(icon, stringResource(label), Modifier.weight(1f)) { onNavigate(target) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SquareCard(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.aspectRatio(1.1f),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ---------- Perfil ----------

@Composable
private fun ProfilePage(settings: SettingsViewModel, onPickPhoto: () -> Unit, onBack: () -> Unit) {
    val defaultName = stringResource(R.string.profile_default_name)
    val name = settings.profileName.ifBlank { defaultName }
    var editing by remember { mutableStateOf(false) }

    PageFrame(stringResource(R.string.profile_title), onBack) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            ProfileAvatar(settings, 120.dp, Modifier.clickable(onClick = onPickPhoto))
            TextButton(onClick = onPickPhoto) { Text(stringResource(R.string.profile_change_photo)) }
        }

        Surface(
            onClick = { editing = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.profile_edit_name), style = MaterialTheme.typography.bodySmall, color = dim())
                Text(name, style = MaterialTheme.typography.titleMedium)
            }
        }

        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.profile_account), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.profile_account_soon), style = MaterialTheme.typography.bodyMedium, color = dim())
        }
    }

    if (editing) {
        var text by remember { mutableStateOf(settings.profileName) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.profile_edit_name)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(40) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.name_hint)) }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    settings.setName(text)
                    editing = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

// ---------- Aparência ----------

private val RainbowBrush = Brush.sweepGradient(
    listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
)

/** Grade de bolinhas de cor, 6 por linha. */
@Composable
private fun SwatchGrid(count: Int, swatch: @Composable (Int) -> Unit) {
    (0 until count).chunked(6).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            row.forEach { swatch(it) }
            repeat(6 - row.size) { Spacer(Modifier.size(44.dp)) }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun Swatch(
    fill: Modifier,
    selected: Boolean,
    checkTint: Color,
    onClick: () -> Unit,
    inner: @Composable () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .then(fill)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = checkTint) else inner()
    }
}

@Composable
private fun AppearancePage(settings: SettingsViewModel, onBack: () -> Unit) {
    val activity = LocalContext.current.findActivity()
    var pickAccent by remember { mutableStateOf(false) }
    var pickBackground by remember { mutableStateOf(false) }
    val dark = isDarkFor(settings.themeMode)
    val black = settings.themeMode == ThemeMode.Black
    val currentBackground = settings.background
    val currentAccent = settings.accent

    PageFrame(stringResource(R.string.appearance_title), onBack) {
        // Idioma
        SettingsCard {
            Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
            val languages = listOf(
                "system" to stringResource(R.string.language_system),
                "en" to "English (United States)",
                "pt" to "Português (Brasil)",
                "es" to "Español",
                "fr" to "Français",
                "de" to "Deutsch",
                "ru" to "Русский"
            )
            languages.forEach { (code, label) ->
                OptionRow(settings.language == code, label) {
                    if (settings.language != code) {
                        settings.updateLanguage(code)
                        activity?.recreate()
                    }
                }
            }
        }

        // Capa do player desenhada com letras
        SettingsCard {
            val context = LocalContext.current
            var cols by remember { mutableStateOf(AsciiPrefs.load(context)) }
            Text(stringResource(R.string.ascii_title), style = MaterialTheme.typography.titleMedium)
            AsciiPrefs.options.forEach { option ->
                val label = if (option == 0) stringResource(R.string.ascii_normal)
                else stringResource(R.string.ascii_cols, option)
                OptionRow(cols == option, label) {
                    cols = option
                    AsciiPrefs.save(context, option)
                }
            }
        }

        // Tema
        SettingsCard {
            Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
            OptionRow(settings.themeMode == ThemeMode.System, stringResource(R.string.theme_system)) {
                settings.setTheme(ThemeMode.System)
            }
            OptionRow(settings.themeMode == ThemeMode.Light, stringResource(R.string.theme_light)) {
                settings.setTheme(ThemeMode.Light)
            }
            OptionRow(settings.themeMode == ThemeMode.Dark, stringResource(R.string.theme_dark)) {
                settings.setTheme(ThemeMode.Dark)
            }
            OptionRow(
                settings.themeMode == ThemeMode.Black,
                stringResource(R.string.theme_black),
                stringResource(R.string.theme_black_desc)
            ) { settings.setTheme(ThemeMode.Black) }
        }

        // Cor de fundo (60% fundo, 30% superfícies)
        SettingsCard {
            Text(stringResource(R.string.bg_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.bg_desc), style = MaterialTheme.typography.bodySmall, color = dim())
            Spacer(Modifier.height(12.dp))
            // 0 = automática, 1..10 = prontas, 11 = qualquer cor (roda)
            SwatchGrid(count = BackgroundPalette.size + 2) { index ->
                when (index) {
                    0 -> Swatch(
                        fill = Modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                        selected = currentBackground == null,
                        checkTint = MaterialTheme.colorScheme.onSurface,
                        onClick = { settings.updateBackground(null) }
                    ) { Text("A", fontWeight = FontWeight.Bold) }
                    BackgroundPalette.size + 1 -> {
                        val custom = currentBackground != null && currentBackground !in BackgroundPalette
                        Swatch(
                            fill = if (custom && currentBackground != null) Modifier.background(currentBackground) else Modifier.background(RainbowBrush),
                            selected = custom,
                            checkTint = if (custom && currentBackground != null && currentBackground.luminance() > 0.5f) Color.Black else Color.White,
                            onClick = { pickBackground = true }
                        ) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.color_custom), tint = Color.White) }
                    }
                    else -> {
                        val color = BackgroundPalette[index - 1]
                        Swatch(
                            fill = Modifier.background(color),
                            selected = currentBackground == color,
                            checkTint = Color.White,
                            onClick = { settings.updateBackground(color) }
                        )
                    }
                }
            }
            Text(stringResource(R.string.palette_rule), style = MaterialTheme.typography.bodySmall, color = dim())
        }

        // Cor de destaque (10%)
        SettingsCard {
            Text(stringResource(R.string.accent), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.accent_desc), style = MaterialTheme.typography.bodySmall, color = dim())
            Spacer(Modifier.height(12.dp))
            SwatchGrid(count = AccentPalette.size + 1) { index ->
                if (index < AccentPalette.size) {
                    val color = AccentPalette[index]
                    Swatch(
                        fill = Modifier.background(color),
                        selected = currentAccent == color,
                        checkTint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                        onClick = { settings.updateAccent(color) }
                    )
                } else {
                    val custom = currentAccent !in AccentPalette
                    Swatch(
                        fill = if (custom) Modifier.background(currentAccent) else Modifier.background(RainbowBrush),
                        selected = custom,
                        checkTint = if (currentAccent.luminance() > 0.5f) Color.Black else Color.White,
                        onClick = { pickAccent = true }
                    ) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.color_custom), tint = Color.White) }
                }
            }
        }
    }

    if (pickBackground) {
        ColorPickerDialog(
            initial = currentBackground ?: BackgroundPalette.first(),
            preview = { picked ->
                val tones = surfaceTones(picked, dark, black)
                Triple(tones.background, tones.container, currentAccent)
            },
            onDismiss = { pickBackground = false },
            onConfirm = {
                settings.updateBackground(it)
                pickBackground = false
            }
        )
    }
    if (pickAccent) {
        ColorPickerDialog(
            initial = currentAccent,
            preview = { picked ->
                val tones = if (currentBackground != null) surfaceTones(currentBackground, dark, black) else defaultTones(dark, black)
                Triple(tones.background, tones.container, picked)
            },
            onDismiss = { pickAccent = false },
            onConfirm = {
                settings.updateAccent(it)
                pickAccent = false
            }
        )
    }
}

// ---------- Sobre ----------

@Composable
private fun AboutPage(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current

    PageFrame(stringResource(R.string.about_title), onBack) {
        SettingsCard {
            Text("WalkSound", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.about_developed_by, GITHUB_USER),
                style = MaterialTheme.typography.bodyMedium,
                color = dim()
            )
            TextButton(onClick = { uriHandler.openUri(GITHUB_PROFILE) }) {
                Text(stringResource(R.string.about_view_github))
            }
        }

        SettingsCard {
            InfoRow(stringResource(R.string.about_version), BuildConfig.VERSION_NAME)
            InfoRow(
                stringResource(R.string.about_license),
                "GPL-3.0",
                onClick = { uriHandler.openUri(LICENSE_URL) }
            )
        }

        SettingsCard {
            Text(stringResource(R.string.about_software), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            InfoRow("Kotlin", BuildConfig.KOTLIN_VERSION)
            InfoRow("Java (JDK)", BuildConfig.JAVA_VERSION)
            InfoRow("Android Gradle Plugin", BuildConfig.AGP_VERSION)
            InfoRow("Gradle", BuildConfig.GRADLE_VERSION)
            InfoRow("Android SDK", "compile ${BuildConfig.COMPILE_SDK} · min 26 · target 35")
            InfoRow("Jetpack Compose BOM", BuildConfig.COMPOSE_BOM_VERSION)
            InfoRow("AndroidX Media3", BuildConfig.MEDIA3_VERSION)
            InfoRow("NewPipeExtractor", BuildConfig.NEWPIPE_VERSION)
            InfoRow("OkHttp", BuildConfig.OKHTTP_VERSION)
            InfoRow("Coil", BuildConfig.COIL_VERSION)
            InfoRow(
                stringResource(R.string.about_android_device),
                "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            )
        }
    }
}

@Composable
internal fun InfoRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), color = dim())
        Text(
            value,
            fontWeight = FontWeight.Medium,
            color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

// ---------- Ajuda e sugestões ----------

@Composable
private fun HelpPage(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current

    PageFrame(stringResource(R.string.help_title), onBack) {
        HelpCard(
            icon = Icons.Default.BugReport,
            title = stringResource(R.string.help_report),
            description = stringResource(R.string.help_report_desc)
        ) { uriHandler.openUri(DISCUSSIONS_PROBLEM) }

        HelpCard(
            icon = Icons.Default.Lightbulb,
            title = stringResource(R.string.help_ideas),
            description = stringResource(R.string.help_ideas_desc)
        ) { uriHandler.openUri(DISCUSSIONS_IDEAS) }

        Text(stringResource(R.string.help_note), style = MaterialTheme.typography.bodySmall, color = dim())
    }
}

@Composable
private fun HelpCard(icon: ImageVector, title: String, description: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = dim())
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = dim())
        }
    }
}

// ---------- Seções que chegam nas próximas atualizações ----------

@Composable
private fun SoonPage(title: String, onBack: () -> Unit) {
    PageFrame(title, onBack) {
        SettingsCard {
            Text(stringResource(R.string.section_soon), color = dim())
        }
    }
}
