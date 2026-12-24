package com.ordeliduarte.walksound.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Altura máxima das listas dentro de diálogos: metade da tela (nunca menos que 160dp). */
@Composable
fun dialogMaxHeight(): Dp = (LocalConfiguration.current.screenHeightDp * 0.5f).dp.coerceAtLeast(160.dp)
