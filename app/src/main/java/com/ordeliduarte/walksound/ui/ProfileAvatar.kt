package com.ordeliduarte.walksound.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ordeliduarte.walksound.R
import com.ordeliduarte.walksound.settings.SettingsViewModel

/** Foto de perfil redonda. Sem foto, mostra um ícone de pessoa. */
@Composable
fun ProfileAvatar(settings: SettingsViewModel, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (settings.hasPhoto) {
            val request = remember(settings.photoVersion) {
                ImageRequest.Builder(context)
                    .data(settings.photoFile)
                    .memoryCacheKey("profile_${settings.photoVersion}")
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = stringResource(R.string.settings_profile),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                Icons.Default.Person,
                contentDescription = stringResource(R.string.settings_profile),
                modifier = Modifier.size(size * 0.6f),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}
