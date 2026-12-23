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
import com.shiny.music.playback.lossless.ProviderStore
import com.shiny.music.playback.lossless.SourceType
import com.shiny.music.playback.lossless.directoryAlbum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ProviderSettingsRow(navController: NavController) {
    val context = LocalContext.current.applicationContext
    val revision by ProviderStore.revision.collectAsState()
    var subtitle by remember { mutableStateOf("Addons, servers, priority and timeouts") }

    LaunchedEffect(revision) {
        val loaded = runCatching { withContext(Dispatchers.IO) { ProviderStore.read(context) } }.getOrNull()
        if (loaded != null) {
            val enabled = loaded.count { it.enabled }
            val pinned = loaded.count { it.enabled && it.priorityPinned }
            val addons = loaded.count { it.type == SourceType.Addon || it.directoryAlbum != null }
            subtitle = buildList {
                if (pinned > 0) add("$pinned priority")
                if (addons > 0) add("$addons addon${if (addons == 1) "" else "s"}")
                add("$enabled active")
            }.joinToString(" · ")
        }
    }

    SettingsNavRow(
        title = "Lossless sources",
        subtitle = subtitle,
        onClick = { navController.navigate("settings/player/sources") },
    )
}
