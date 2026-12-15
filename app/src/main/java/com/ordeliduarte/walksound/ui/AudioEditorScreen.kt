package com.ordeliduarte.walksound.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.data.AppStorage
import com.ordeliduarte.walksound.data.AudioEdit
import com.ordeliduarte.walksound.data.AudioFetcher
import com.ordeliduarte.walksound.data.DownloadCenter
import com.ordeliduarte.walksound.data.DownloadItem
import com.ordeliduarte.walksound.data.LocalStore
import com.ordeliduarte.walksound.player.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val MIN_CLIP_US = 500_000L

private fun time(us: Long): String {
    val tenths = us / 100_000
    return "%d:%02d.%d".format(tenths / 600, tenths / 10 % 60, tenths % 10)
}

/** Editor de música: corte do começo e do fim, fades, volume, velocidade e gravação. */
@Composable
fun AudioEditorScreen(vm: PlayerViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val track = remember { vm.currentTrack() }

    var peaks by remember { mutableStateOf<AudioEdit.Peaks?>(null) }
    var source by remember { mutableStateOf<File?>(null) }
    var failed by remember { mutableStateOf(false) }

    var startUs by remember { mutableLongStateOf(0L) }
    var endUs by remember { mutableLongStateOf(0L) }
    var fadeIn by remember { mutableFloatStateOf(0f) }
    var fadeOut by remember { mutableFloatStateOf(0f) }
    var volume by remember { mutableFloatStateOf(1f) }
    var normalize by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var wav by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(track.title + " " + context.getString(R.string.editor_edited)) }

    var working by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var previewJob by remember { mutableStateOf<Job?>(null) }

    // Abre o editor com a música pausada
    LaunchedEffect(Unit) {
        if (vm.isPlaying) vm.togglePlay()
        try {
            val file = withContext(Dispatchers.IO) { AudioFetcher.get(context, track.url) }
            val data = withContext(Dispatchers.Default) { AudioEdit.peaks(file.path) }
            source = file
            peaks = data
            endUs = data.durationUs
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            failed = true
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            previewJob?.cancel()
            File(context.cacheDir, "editor").deleteRecursively()
        }
    }

    fun params() = AudioEdit.Params(fadeIn, fadeOut, volume, normalize, speed)
    fun dir() = File(context.cacheDir, "editor").apply { mkdirs() }

    /** Corta e aplica os efeitos; devolve o som pronto. */
    suspend fun render(): AudioEdit.Pcm = withContext(Dispatchers.IO) {
        val raw = AudioEdit.decodeRange(source!!.path, startUs, endUs, File(dir(), "raw.pcm"))
        AudioEdit.process(raw, params(), File(dir(), "done.pcm"))
    }

    suspend fun encode(): File = withContext(Dispatchers.IO) {
        val pcm = render()
        val out = File(dir(), if (wav) "export.wav" else "export.m4a")
        if (wav) AudioEdit.encodeWav(pcm, out) else AudioEdit.encodeAac(pcm, out)
        out
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewing = false
    }

    fun fail() = Toast.makeText(context, R.string.save_failed, Toast.LENGTH_SHORT).show()

    fun preview() {
        stopPreview()
        previewJob = scope.launch {
            working = true
            try {
                val pcm = render()
                working = false
                previewing = true
                progress = 0f
                withContext(Dispatchers.IO) { AudioEdit.play(pcm, { isActive }, { progress = it }) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                fail()
            } finally {
                working = false
                previewing = false
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            scope.launch {
                working = true
                try {
                    val file = encode()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                    }
                    Toast.makeText(context, R.string.save_done, Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    fail()
                }
                working = false
            }
        }
    }

    fun saveToLibrary() {
        stopPreview()
        scope.launch {
            working = true
            try {
                val file = encode()
                withContext(Dispatchers.IO) {
                    val app = context.applicationContext
                    val url = "walksound-edit://" + UUID.randomUUID()
                    val key = AudioFetcher.keyOf(url)
                    val target = File(AppStorage.musicDir(app), "$key.audio")
                    file.copyTo(target, overwrite = true)
                    val original = LocalStore.get(app).getDownload(track.url)
                    val cover = original?.coverUri?.let { android.net.Uri.parse(it).path }?.let { File(it) }
                        ?.takeIf { it.exists() }?.let {
                            val copy = File(AppStorage.coversDir(app), "$key.jpg")
                            it.copyTo(copy, overwrite = true)
                            android.net.Uri.fromFile(copy).toString()
                        }
                    DownloadCenter.addLocal(
                        app,
                        DownloadItem(
                            url = url,
                            title = name.trim().ifEmpty { track.title },
                            artist = track.artist,
                            thumbnail = track.thumbnail?.takeIf { it.startsWith("http") },
                            coverUri = cover,
                            file = target.absolutePath,
                            size = target.length(),
                            addedAt = System.currentTimeMillis(),
                            status = DownloadItem.STATUS_DONE,
                            error = null
                        )
                    )
                }
                Toast.makeText(context, R.string.editor_saved_library, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                fail()
            }
            working = false
        }
    }

    BackHandler { stopPreview(); onDismiss() }
    Dialog(onDismissRequest = { stopPreview(); onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { stopPreview(); onDismiss() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                    Text(stringResource(R.string.editor_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Text(track.title, maxLines = 1)

                val data = peaks
                when {
                    failed -> Text(stringResource(R.string.editor_error))
                    data == null -> {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.editor_loading))
                    }
                    else -> {
                        Waveform(data, startUs, endUs, if (previewing) progress else -1f) { s, e ->
                            startUs = s
                            endUs = e
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.editor_start) + ": " + time(startUs))
                            Text(stringResource(R.string.editor_end) + ": " + time(endUs))
                        }
                        Text(stringResource(R.string.editor_length, time(endUs - startUs)))
                        // Ajuste fino de 0,1 s
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Row {
                                TextButton(onClick = { startUs = (startUs - 100_000).coerceAtLeast(0) }) { Text("−0,1") }
                                TextButton(onClick = { startUs = min(startUs + 100_000, endUs - MIN_CLIP_US) }) { Text("+0,1") }
                            }
                            Row {
                                TextButton(onClick = { endUs = max(endUs - 100_000, startUs + MIN_CLIP_US) }) { Text("−0,1") }
                                TextButton(onClick = { endUs = min(endUs + 100_000, data.durationUs) }) { Text("+0,1") }
                            }
                        }

                        Labeled(stringResource(R.string.editor_fade_in), "%.1f s".format(fadeIn)) {
                            Slider(value = fadeIn, onValueChange = { fadeIn = it }, valueRange = 0f..10f)
                        }
                        Labeled(stringResource(R.string.editor_fade_out), "%.1f s".format(fadeOut)) {
                            Slider(value = fadeOut, onValueChange = { fadeOut = it }, valueRange = 0f..10f)
                        }
                        Labeled(stringResource(R.string.editor_volume), "${(volume * 100).toInt()}%") {
                            Slider(value = volume, onValueChange = { volume = it }, valueRange = 0.25f..3f)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.editor_normalize), modifier = Modifier.weight(1f))
                            Switch(checked = normalize, onCheckedChange = { normalize = it })
                        }
                        Labeled(stringResource(R.string.editor_speed), "%.2fx".format(speed)) {
                            Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.5f..2f)
                        }
                        Text(stringResource(R.string.editor_speed_note), style = MaterialTheme.typography.bodySmall)

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(80) },
                            label = { Text(stringResource(R.string.editor_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.editor_format))
                            FilterChip(selected = !wav, onClick = { wav = false }, label = { Text("M4A") })
                            FilterChip(selected = wav, onClick = { wav = true }, label = { Text("WAV") })
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { if (previewing) stopPreview() else preview() },
                                enabled = !working || previewing
                            ) { Text(stringResource(if (previewing) R.string.editor_stop else R.string.editor_preview)) }
                            OutlinedButton(
                                onClick = {
                                    startUs = 0
                                    endUs = data.durationUs
                                    fadeIn = 0f; fadeOut = 0f; volume = 1f; normalize = false; speed = 1f
                                },
                                enabled = !working
                            ) { Text(stringResource(R.string.editor_reset)) }
                        }
                        Button(onClick = { saveToLibrary() }, enabled = !working, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.editor_save_library))
                        }
                        OutlinedButton(
                            onClick = { exportLauncher.launch(name.trim().ifEmpty { "WalkSound" } + if (wav) ".wav" else ".m4a") },
                            enabled = !working,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.editor_export)) }
                        if (working) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(Modifier.height(20.dp))
                                Text(stringResource(R.string.editor_working))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Labeled(label: String, value: String, content: @Composable () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(value)
        }
        content()
    }
}

/** Onda sonora com duas alças: arraste para escolher onde começa e termina. */
@Composable
private fun Waveform(peaks: AudioEdit.Peaks, startUs: Long, endUs: Long, playhead: Float, onChange: (Long, Long) -> Unit) {
    val start by rememberUpdatedState(startUs)
    val end by rememberUpdatedState(endUs)
    val update by rememberUpdatedState(onChange)
    val duration = peaks.durationUs.coerceAtLeast(1L)
    val inside = MaterialTheme.colorScheme.primary
    val outside = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .pointerInput(duration) {
                var active = 0
                detectDragGestures(
                    onDragStart = { offset ->
                        val sx = start.toFloat() / duration * size.width
                        val ex = end.toFloat() / duration * size.width
                        active = if (abs(offset.x - sx) <= abs(offset.x - ex)) 0 else 1
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val t = (change.position.x / size.width * duration).toLong().coerceIn(0L, duration)
                        val minimum = min(MIN_CLIP_US, duration)
                        if (active == 0) update(min(t, end - minimum).coerceAtLeast(0L), end)
                        else update(start, max(t, start + minimum).coerceAtMost(duration))
                    }
                )
            }
    ) {
        val bars = peaks.values
        val step = size.width / bars.size
        val startX = startUs.toFloat() / duration * size.width
        val endX = endUs.toFloat() / duration * size.width
        bars.forEachIndexed { i, value ->
            val x = i * step + step / 2
            val h = max(2f, value * size.height)
            drawLine(
                if (x in startX..endX) inside else outside,
                Offset(x, (size.height - h) / 2),
                Offset(x, (size.height + h) / 2),
                strokeWidth = max(1f, step * 0.7f)
            )
        }
        listOf(startX, endX).forEach { x ->
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4f)
            drawCircle(Color.White, 10f, Offset(x, size.height / 2))
        }
        if (playhead >= 0f) {
            val x = startX + (endX - startX) * playhead
            drawLine(Color.Red, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3f)
        }
    }
}
