package com.ordeliduarte.walksound.ui

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.audio.AudioViewModel
import com.ordeliduarte.walksound.chat.ChatViewModel
import com.ordeliduarte.walksound.player.PlayerViewModel
import com.ordeliduarte.walksound.settings.SettingsViewModel
import com.ordeliduarte.walksound.update.UpdateViewModel

private enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    Inicio(R.string.tab_home, Icons.Default.Home),
    Buscar(R.string.tab_search, Icons.Default.Search),
    Biblioteca(R.string.tab_library, Icons.AutoMirrored.Filled.List),
    Conversas(R.string.tab_chats, Icons.Default.ChatBubble)
}

/**
 * Guarda a pilha de telas (playlist, artista, baixadas) quando o app é recriado.
 * Álbum e conversa não entram: dependem de dados que não cabem aqui, então voltam para a aba.
 */
private val StackSaver = listSaver<List<Detail>, String>(
    save = { stack ->
        stack.takeWhile { it !is Detail.Album && it !is Detail.Chat }.map {
            when (it) {
                is Detail.PlaylistPage -> "p:" + it.id
                Detail.Downloaded -> "d:"
                is Detail.Artist -> "a:" + it.name
                else -> "d:"
            }
        }
    },
    restore = { saved ->
        saved.mapNotNull { s ->
            when {
                s.startsWith("p:") -> Detail.PlaylistPage(s.substring(2))
                s.startsWith("a:") -> Detail.Artist(s.substring(2))
                s == "d:" -> Detail.Downloaded
                else -> null
            }
        }
    }
)

@Composable
fun WalkSoundApp(
    vm: PlayerViewModel,
    settings: SettingsViewModel,
    audio: AudioViewModel,
    chat: ChatViewModel,
    update: UpdateViewModel,
    onPickPhoto: () -> Unit,
    onUnlock: () -> Unit,
    onExit: () -> Unit
) {
    WalkSoundTheme(mode = settings.themeMode, accent = settings.accent, background = settings.background) {
        var tab by rememberSaveable { mutableStateOf(Tab.Inicio) }
        var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
        var expanded by rememberSaveable { mutableStateOf(false) }
        var stack by rememberSaveable(stateSaver = StackSaver) { mutableStateOf(listOf<Detail>()) }

        // Voltar dentro das configurações: sub-tela -> menu -> início
        BackHandler(enabled = page != null) {
            page = if (page == SettingsPage.Main) null else SettingsPage.Main
        }
        // Voltar nas telas de artista, álbum, playlist e conversa
        BackHandler(enabled = page == null && stack.isNotEmpty()) {
            stack = stack.dropLast(1)
        }

        // Voltar numa aba que não é o Início leva para o Início antes de sair do app
        BackHandler(enabled = page == null && stack.isEmpty() && tab != Tab.Inicio) {
            tab = Tab.Inicio
        }

        val openArtist: (String) -> Unit = { name ->
            expanded = false
            page = null
            stack = stack + Detail.Artist(name)
        }

        // Atualização: verifica ao abrir o app
        LaunchedEffect(Unit) { update.checkOnStart() }

        // Protege a tela (sem capturas nem miniatura nos "recentes") no chat e quando o bloqueio está ligado
        val activity = LocalContext.current.findActivity()
        val inChat = tab == Tab.Conversas || page == SettingsPage.Privacy || stack.lastOrNull() is Detail.Chat
        // No chat o print é liberado; a tela de privacidade (chave de acesso) continua protegida
        val secure = page == SettingsPage.Privacy || (settings.appLock && !inChat)
        LaunchedEffect(secure) {
            activity?.window?.let { window ->
                if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        val hideBars = page == null && stack.lastOrNull() is Detail.Chat

        Box(Modifier.fillMaxSize()) {
            Scaffold(
                bottomBar = {
                    if (!hideBars) {
                        Column {
                            MiniPlayer(vm) { expanded = true }
                            NavigationBar {
                                Tab.entries.forEach { t ->
                                    NavigationBarItem(
                                        selected = page == null && stack.isEmpty() && tab == t,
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
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                    val currentPage = page
                    if (currentPage != null) {
                        SettingsHost(
                            page = currentPage,
                            settings = settings,
                            vm = vm,
                            audio = audio,
                            chat = chat,
                            onNavigate = { page = it },
                            onPickPhoto = onPickPhoto
                        )
                    } else if (stack.isNotEmpty()) {
                        when (val detail = stack.last()) {
                            is Detail.PlaylistPage -> PlaylistPage(vm, chat, detail.id) { stack = stack.dropLast(1) }
                            Detail.Downloaded -> DownloadedPage(vm) { stack = stack.dropLast(1) }
                            is Detail.Artist -> ArtistPage(
                                vm = vm,
                                name = detail.name,
                                onBack = { stack = stack.dropLast(1) },
                                onOpenAlbum = { stack = stack + Detail.Album(it) }
                            )
                            is Detail.Album -> AlbumPage(vm, detail.item) { stack = stack.dropLast(1) }
                            is Detail.Chat -> ChatScreen(chat, vm, detail.summary) { stack = stack.dropLast(1) }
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
                            Tab.Conversas -> ConversationsScreen(chat, vm) { stack = stack + Detail.Chat(it) }
                        }
                    }
                }
            }

            if (expanded && vm.hasMedia) {
                FullPlayer(vm, onClose = { expanded = false }, onOpenArtist = openArtist)
            }

            // Os avisos de atualização só aparecem com o app desbloqueado
            if (!settings.locked) {
                UpdateGate(update, onExit)
            }

            // Cobre tudo enquanto o app está bloqueado
            if (settings.locked) {
                LaunchedEffect(Unit) { onUnlock() }
                LockScreen(onUnlock)
            }
        }
    }
}
