package com.shiny.music.ui.liquid.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.shiny.music.ui.liquid.customize.CustomizeLook
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.shiny.music.BuildConfig
import com.shiny.music.R
import com.shiny.music.constants.AccountNameKey
import com.shiny.music.shinymusic.updater.rememberAvailableUpdate
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidSearchField
import com.shiny.music.utils.rememberPreference

private data class Category(
    val title: String,
    val route: String,
    val glyph: Painter,
    val value: String? = null,
    val badge: Boolean = false,
)

@Composable
fun SettingsHomeScreen(navController: NavController) {
    val colors = Liquid.colors
    var query by rememberSaveable { mutableStateOf("") }
    val updateAvailable = rememberAvailableUpdate() != null
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (SettingsSearchRequest.pending) {
            SettingsSearchRequest.pending = false
            runCatching { focus.requestFocus() }
        }
    }

    val lockScreenOn by rememberPreference(com.shiny.music.ui.liquid.lockscreen.LockScreenPrefs.Enabled, false)
    val personal = listOf(
        Category("Customisation", "settings/customize", painterResource(R.drawable.tune), value = CustomizeLook.theme.title),
        Category("Library & Home", "settings/library", painterResource(R.drawable.library_music_outlined), value = CustomizeLook.homeStyle.title),
        Category("Appearance", "settings/appearance", painterResource(R.drawable.palette)),
        Category("Lock Screen", "settings/lockscreen", rememberVectorPainter(Icons.Rounded.Lock), value = if (lockScreenOn) "On" else "Off"),
    )
    val listening = listOf(
        Category("Audio", "settings/audio", rememberVectorPainter(Icons.Rounded.GraphicEq)),
        Category("Playback", "settings/player", painterResource(R.drawable.music_note)),
        Category("Now Playing", "settings/now_playing", painterResource(R.drawable.queue_music)),
        Category("App Behaviour", "settings/behaviour", painterResource(R.drawable.tune)),
    )
    val peopleAndRooms = listOf(
        Category(stringResource(R.string.integrations), "settings/integrations", painterResource(R.drawable.link)),
        Category(stringResource(R.string.social_title), "settings/social", rememberVectorPainter(Icons.Rounded.People)),
        Category(stringResource(R.string.listen_together), "settings/together", painterResource(R.drawable.group)),
    )
    val storageAndData = listOf(
        Category("Privacy", "settings/privacy", rememberVectorPainter(Icons.Rounded.Lock)),
        Category("Downloads & Storage", "settings/storage", painterResource(R.drawable.download)),
        Category("Import", "settings/import", painterResource(R.drawable.playlist_add)),
        Category("Backup", "settings/backup_restore", painterResource(R.drawable.restore)),
        Category("Supported Links", "settings/supported_links", painterResource(R.drawable.language)),
    )
    val aboutCategory = Category(
        title = stringResource(R.string.about),
        route = "settings/about",
        glyph = painterResource(R.drawable.info),
        value = "v${BuildConfig.VERSION_NAME}",
        badge = updateAvailable,
    )

    val groups = listOf(
        "Personalise" to personal,
        "Listening" to listening,
        "Privacy & data" to storageAndData,
        "Connections" to peopleAndRooms,
    )
    val categories = groups.flatMap { it.second } + aboutCategory
    val catalog = remember(categories.map { it.title }) {
        val pages = categories.map { SettingsEntry(it.title, "Settings", it.route) }
        (visibleCatalog(settingsCatalog()) + pages).distinctBy { it.route to it.title }
    }
    val matches = remember(query, catalog) { catalog.search(query) }

    SettingsPage(title = stringResource(R.string.settings), navController = navController, search = false) {
        item(key = "search") {
            LiquidSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search settings",
                focusRequester = focus,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsCardMargin)
                    .padding(top = 4.dp, bottom = 2.dp),
            )
        }
        if (query.isNotBlank()) {
            if (matches.isEmpty()) {
                item(key = "no_results") {
                    Text(
                        text = "Nothing matches “$query”",
                        fontSize = 15.sp,
                        color = colors.secondaryLabel,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp, start = SettingsGutter, end = SettingsGutter),
                    )
                }
            } else {
                itemsIndexed(matches, key = { _, entry -> entry.route + "/" + entry.title }) { index, entry ->
                    SettingsNavRow(
                        title = entry.title,
                        subtitle = entry.page,
                        divider = index != matches.lastIndex,
                        modifier = Modifier.padding(horizontal = SettingsCardMargin),
                        onClick = { navController.navigate(entry.route) },
                    )
                }
            }
            item(key = "tail") { SettingsTailSpace() }
            return@SettingsPage
        }

        groups.forEach { (heading, rows) ->
            item(key = heading) {
                SettingsSection(title = heading) {
                    rows.forEachIndexed { i, row ->
                        CategoryNavRow(row, divider = i != rows.lastIndex) { navController.navigate(row.route) }
                    }
                }
            }
        }
        item(key = "group_about") {
            SettingsSection {
                CategoryNavRow(aboutCategory, divider = false) { navController.navigate(aboutCategory.route) }
            }
        }
        item(key = "tail") { SettingsTailSpace(40.dp) }
    }
}

@Composable
fun ShinyHubScreen(navController: NavController, imageUrl: String? = null) {
    val accountName by rememberPreference(AccountNameKey, "")
    val first = accountName.trim().substringBefore(' ')
    val lockScreenOn by rememberPreference(com.shiny.music.ui.liquid.lockscreen.LockScreenPrefs.Enabled, false)
    val destinations = listOf(
        Category(stringResource(R.string.listen_together), "together", painterResource(R.drawable.group)),
        Category("Audio", "settings/audio", rememberVectorPainter(Icons.Rounded.GraphicEq)),
        Category("Customisation", "settings/customize", painterResource(R.drawable.palette)),
        Category("Lock Screen", "settings/lockscreen", rememberVectorPainter(Icons.Rounded.Lock), value = if (lockScreenOn) "On" else null),
        Category(stringResource(R.string.settings), "settings", painterResource(R.drawable.settings)),
        Category(stringResource(R.string.integrations), "settings/integrations", painterResource(R.drawable.link)),
    )
    SettingsPage(title = if (first.isNotBlank()) "Hey, $first!" else "Hey there!", navController = navController, search = false) {
        item(key = "profile") {
            ListenerCard(imageUrl) {
                navController.navigate("settings/profile") { launchSingleTop = true }
            }
        }
        item(key = "hub_app") {
            SettingsSection {
                destinations.forEachIndexed { i, item ->
                    CategoryNavRow(item, divider = i != destinations.lastIndex) {
                        navController.navigate(item.route) { launchSingleTop = true }
                    }
                }
            }
        }
        item(key = "tail") { SettingsTailSpace(40.dp) }
    }
}

@Composable
private fun CategoryNavRow(
    category: Category,
    divider: Boolean,
    onClick: () -> Unit,
) {
    SettingsNavRow(
        title = category.title,
        value = category.value,
        badge = category.badge,
        divider = divider,
        glyph = {
            Icon(
                painter = category.glyph,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        },
        onClick = onClick,
    )
}

private val BehaviourTitles = setOf(
    "Data Saver", "Count a listen after", "Skip tracks that fail", "Stop when Shiny is swiped away",
    "Volume slider", "Keep screen on", "Keep screen on while playing", "Content country", "App language",
)

private val BehaviourNames = mapOf("Count a listen after" to "Count songs after", "Content country" to "Default country", "Stop when Shiny is swiped away" to "Stop when SHINY is swiped away")

private val VisibleRoutes = setOf(
    "settings/privacy", "settings/now_playing", "settings/library", "settings/library/charts",
    "settings/library/sources", "settings/recommendations",
    "settings/player", "settings/player/sources",
    "settings/social", "settings/appearance", "settings/audio", "settings/equalizer", "settings/audio/effects", "settings/audio/transition", "settings/customize", "settings/lockscreen", "settings/youtube", "settings/integrations", "settings/spotify_import", "settings/storage", "settings/backup_restore", "settings/import", "settings/discord", "settings/together",
    "settings/library/organise", "settings/library/organise/smart", "settings/library/organise/folders", "settings/library/organise/browse", "settings/library/organise/tags", "settings/library/organise/duplicates",
    "settings/integrations/listen_together", "settings/supported_links", "settings/about", "settings/changelog", "settings/update",
)

internal fun visibleCatalog(all: List<SettingsEntry>): List<SettingsEntry> = all.mapNotNull { e ->
    when {
        e.title in BehaviourTitles -> e.copy(title = BehaviourNames[e.title] ?: e.title, page = "App Behaviour", route = "settings/behaviour")
        e.route == "settings/account" && e.title.contains("Spotify", ignoreCase = true) -> e.copy(page = "Integrations", route = "settings/spotify_import")
        e.route == "settings/account" && !e.title.contains("ListenBrainz", ignoreCase = true) && !e.title.contains("Amazon", ignoreCase = true) ->
            e.copy(page = "YouTube Music", route = "settings/youtube")
        e.route in VisibleRoutes -> e
        else -> null
    }
}
