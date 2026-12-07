package com.ordeliduarte.walksound.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.audio.AudioViewModel
import com.ordeliduarte.walksound.player.PlayerViewModel
import com.ordeliduarte.walksound.settings.SettingsViewModel

private enum class Tab(@StringRes val label: Int, val icon: ImageVector, @StringRes val soon: Int?) {
    Inicio(R.string.tab_home, Icons.Default.Home, null),
    Buscar(R.string.tab_search, Icons.Default.Search, null),
    Biblioteca(R.string.tab_library, Icons.AutoMirrored.Filled.List, null),
    Conversas(R.string.tab_chats, Icons.Default.Email, R.string.soon_chats)
}

@Composable
fun WalkSoundApp(
    vm: PlayerViewModel,
    settings: SettingsViewModel,
    audio: AudioViewModel,
    onPickPhoto: () -> Unit
) {
    WalkSoundTheme(mode = settings.themeMode, accent = settings.accent, background = settings.background) {
        var tab by rememberSaveable { mutableStateOf(Tab.Inicio) }
        var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
        var expanded by rememberSaveable { mutableStateOf(false) }
        var stack by remember { mutableStateOf(listOf<Detail>()) }

        // Voltar dentro das configurações: sub-tela -> menu -> início
        BackHandler(enabled = page != null) {
            page = if (page == SettingsPage.Main) null else SettingsPage.Main
        }
        // Voltar nas telas de artista, álbum e playlist
        BackHandler(enabled = page == null && stack.isNotEmpty()) {
            stack = stack.dropLast(1)
        }

        val openArtist: (String) -> Unit = { name ->
            expanded = false
            page = null
            stack = stack + Detail.Artist(name)
        }

        Box(Modifier.fillMaxSize()) {
            Scaffold(
                bottomBar = {
                    Column {
                        MiniPlayer(vm) { expanded = true }
                        NavigationBar {
                            Tab.entries.forEach { t ->
                                NavigationBarItem(
                                    selected = page == null && tab == t,
                                    onClick = {
                                        tab = t
                                        page = null
                                        stack = emptyList()
                                    },
                                    icon = { Icon(t.icon, contentDescription = stringResource(t.label)) },
                                    label = { Text(stringResource(t.label)) }
                                )
                            }
                        }
                    }
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    val currentPage = page
                    if (currentPage != null) {
                        SettingsHost(
                            page = currentPage,
                            settings = settings,
                            vm = vm,
                            audio = audio,
                            onNavigate = { page = it },
                            onPickPhoto = onPickPhoto
                        )
                    } else if (stack.isNotEmpty()) {
                        when (val detail = stack.last()) {
                            is Detail.PlaylistPage -> PlaylistPage(vm, detail.id) { stack = stack.dropLast(1) }
                            Detail.Downloaded -> DownloadedPage(vm) { stack = stack.dropLast(1) }
                            is Detail.Artist -> ArtistPage(
                                vm = vm,
                                name = detail.name,
                                onBack = { stack = stack.dropLast(1) },
                                onOpenAlbum = { stack = stack + Detail.Album(it) }
                            )
                            is Detail.Album -> AlbumPage(vm, detail.item) { stack = stack.dropLast(1) }
                        }
                    } else {
                        when (tab) {
                            Tab.Inicio -> HomeScreen(vm, settings) { page = SettingsPage.Main }
                            Tab.Buscar -> SearchScreen(vm, onOpenArtist = openArtist)
                            Tab.Biblioteca -> LibraryScreen(
                                vm = vm,
                                onOpenPlaylist = { stack = stack + Detail.PlaylistPage(it) },
                                onOpenDownloaded = { stack = stack + Detail.Downloaded }
                            )
                            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    stringResource(tab.label) + "\n" +
                                        stringResource(R.string.coming_soon_fmt, tab.soon?.let { stringResource(it) }.orEmpty()),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            if (expanded && vm.hasMedia) {
                FullPlayer(vm, onClose = { expanded = false }, onOpenArtist = openArtist)
            }
        }
    }
}
