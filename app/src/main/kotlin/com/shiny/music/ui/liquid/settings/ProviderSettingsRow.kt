package com.shiny.music.ui.liquid.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import androidx.compose.ui.res.stringResource
import com.shiny.music.R
import com.shiny.music.playback.lossless.ProviderStore
import com.shiny.music.playback.lossless.SourceType
import com.shiny.music.playback.lossless.directoryAlbum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ProviderSettingsRow(navController: NavController) {
    val context = LocalContext.current.applicationContext
    val revision by ProviderStore.revision.collectAsState()
    var subtitle by remember { mutableStateOf(context.getString(R.string.lossless_addons_servers_priority_and_timeouts)) }

    LaunchedEffect(revision) {
        val loaded = runCatching { withContext(Dispatchers.IO) { ProviderStore.read(context) } }.getOrNull()
        if (loaded != null) {
            val enabled = loaded.count { it.enabled }
            val pinned = loaded.count { it.enabled && it.priorityPinned }
            val addons = loaded.count { it.type == SourceType.Addon || it.directoryAlbum != null }
            subtitle = buildList {
                if (pinned > 0) add(context.getString(R.string.lossless_priority_2, pinned))
                if (addons > 0) add(context.resources.getQuantityString(R.plurals.lossless_addons, addons, addons))
                add(context.getString(R.string.lossless_active, enabled))
            }.joinToString(" · ")
        }
    }

    SettingsNavRow(
        title = stringResource(R.string.lossless_lossless_sources),
        subtitle = subtitle,
        onClick = { navController.navigate("settings/player/sources") },
    )
}
