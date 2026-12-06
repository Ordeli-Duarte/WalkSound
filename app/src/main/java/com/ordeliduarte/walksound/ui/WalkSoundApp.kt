package com.ordeliduarte.walksound.ui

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.ordeliduarte.walksound.player.PlayerViewModel

private enum class Tab(val label: String, val icon: ImageVector, val soon: String) {
    Inicio("Início", Icons.Default.Home, ""),
    Buscar("Buscar", Icons.Default.Search, ""),
    Biblioteca("Biblioteca", Icons.AutoMirrored.Filled.List, "Suas músicas baixadas"),
    Conversas("Conversas", Icons.Default.Email, "Chat e playlists em conjunto")
}

@Composable
fun WalkSoundApp(vm: PlayerViewModel) {
    WalkSoundTheme {
        var tab by remember { mutableStateOf(Tab.Inicio) }
        var expanded by remember { mutableStateOf(false) }

        Box(Modifier.fillMaxSize()) {
            Scaffold(
                bottomBar = {
                    Column {
                        MiniPlayer(vm) { expanded = true }
                        NavigationBar {
                            Tab.entries.forEach { t ->
                                NavigationBarItem(
                                    selected = tab == t,
                                    onClick = { tab = t },
                                    icon = { Icon(t.icon, contentDescription = t.label) },
                                    label = { Text(t.label) }
                                )
                            }
                        }
                    }
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (tab) {
                        Tab.Inicio -> HomeScreen(vm)
                        Tab.Buscar -> SearchScreen(vm)
                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("${tab.label}\nEm breve: ${tab.soon}")
                        }
                    }
                }
            }

            if (expanded && vm.hasMedia) {
                FullPlayer(vm) { expanded = false }
            }
        }
    }
}
