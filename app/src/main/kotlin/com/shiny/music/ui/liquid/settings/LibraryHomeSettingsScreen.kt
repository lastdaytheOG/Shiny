package com.shiny.music.ui.liquid.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import com.shiny.music.constants.CombineDownloadsWithDeviceKey
import com.shiny.music.constants.GridItemSize
import com.shiny.music.constants.LocalCoversOnlineKey
import com.shiny.music.constants.GridItemsSizeKey
import com.shiny.music.constants.ListenTogetherInTopBarKey
import com.shiny.music.constants.ShowSpeedDialKey
import com.shiny.music.constants.SwipeToSongKey
import com.shiny.music.constants.TopSize
import com.shiny.music.constants.DefaultOpenTabKey
import com.shiny.music.constants.HomeChartsCountryKey
import com.shiny.music.constants.SpotifyHomeMixesKey
import com.shiny.music.constants.SpotifySpDcKey
import com.shiny.music.R
import androidx.compose.ui.res.stringResource
import com.shiny.music.home.HomeCharts
import com.shiny.music.ui.liquid.customize.CustomizePrefs
import com.shiny.music.ui.liquid.customize.DefaultSwipeLeft
import com.shiny.music.ui.liquid.customize.DefaultSwipeRight
import com.shiny.music.ui.screens.settings.NavigationTab
import com.shiny.music.utils.rememberEnumPreference
import com.shiny.music.utils.rememberPreference
import kotlin.math.roundToInt

@Composable
fun LibraryHomeSettingsScreen(navController: NavController) {
    var defaultTab by rememberEnumPreference(DefaultOpenTabKey, NavigationTab.HOME)
    var togetherInLibrary by rememberPreference(ListenTogetherInTopBarKey, true)
    var pinned by rememberPreference(ShowSpeedDialKey, true)
    var gridSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.SMALL)
    var swipeToQueue by rememberPreference(SwipeToSongKey, true)
    val swipeRightAction by rememberEnumPreference(CustomizePrefs.SwipeRight, DefaultSwipeRight)
    val swipeLeftAction by rememberEnumPreference(CustomizePrefs.SwipeLeft, DefaultSwipeLeft)
    var topLength by rememberPreference(TopSize, "50")
    val chartsSetting by rememberPreference(HomeChartsCountryKey, HomeCharts.AUTO)
    var spotifyMixes by rememberPreference(SpotifyHomeMixesKey, true)
    var combineDownloads by rememberPreference(CombineDownloadsWithDeviceKey, false)
    var coversOnline by rememberPreference(LocalCoversOnlineKey, true)
    val spotifySession by rememberPreference(SpotifySpDcKey, "")
    val context = LocalContext.current
    val detectedCountry = remember { HomeCharts.detectCountry(context) }

    SettingsPage(title = "Library & Home", navController = navController) {
        item(key = "start") {
            SettingsSection(title = "Opening") {
                SettingsChoiceRow(
                    title = "Open Shiny on",
                    options = listOf(NavigationTab.HOME, NavigationTab.SEARCH, NavigationTab.LIBRARY),
                    selected = defaultTab,
                    label = {
                        when (it) {
                            NavigationTab.HOME -> "Home"
                            NavigationTab.SEARCH -> "Search"
                            NavigationTab.LIBRARY -> "Library"
                        }
                    },
                    onSelect = { defaultTab = it },
                    divider = false,
                )
            }
        }

        item(key = "tabs") {
            SettingsSection(title = "Tab bar") {
                SettingsToggleRow(
                    title = "Listen Together tab",
                    checked = !togetherInLibrary,
                    onCheckedChange = { togetherInLibrary = !it },
                    divider = false,
                )
            }
        }

        item(key = "home") {
            SettingsSection(title = "Home") {
                SettingsToggleRow(
                    title = "Pinned shelf",
                    subtitle = "Pins first on Home",
                    checked = pinned,
                    onCheckedChange = { pinned = it },
                )
                SettingsNavRow(
                    title = "Recommendations",
                    subtitle = "Style, feedback, what SHINY has noticed",
                    onClick = { navController.navigate("settings/recommendations") },
                )
                SettingsNavRow(
                    title = "Charts",
                    value = homeChartsLabel(chartsSetting, detectedCountry),
                    onClick = { navController.navigate("settings/library/charts") },
                )
                if (spotifySession.isNotBlank()) {
                    SettingsToggleRow(
                        title = stringResource(R.string.spotify_home_mixes),
                        checked = spotifyMixes,
                        onCheckedChange = { spotifyMixes = it },
                    )
                } else {
                    SettingsNavRow(
                        title = stringResource(R.string.spotify_home_mixes),
                        value = "Connect",
                        onClick = { navController.navigate("settings/spotify_import") },
                    )
                }
                SettingsSliderRow(
                    title = "Top list length",
                    value = topLength.toFloatOrNull() ?: 50f,
                    onValueChange = { topLength = it.roundToInt().toString() },
                    valueRange = 5f..100f,
                    steps = 18,
                    valueLabel = "$topLength songs",
                    divider = false,
                )
            }
        }

        item(key = "browsing") {
            SettingsSection(title = "Browsing") {
                SettingsChoiceRow(
                    title = "Grid size",
                    options = listOf(GridItemSize.SMALL, GridItemSize.BIG),
                    selected = gridSize,
                    label = { if (it == GridItemSize.BIG) "Large" else "Small" },
                    onSelect = { gridSize = it },
                )
                SettingsToggleRow(
                    title = "Swipe a song row",
                    subtitle = "Left: ${swipeLeftAction.pill}, Right: ${swipeRightAction.pill}",
                    checked = swipeToQueue,
                    onCheckedChange = { swipeToQueue = it },
                    divider = false,
                )
            }
        }

        item(key = "organise") {
            SettingsSection {
                SettingsNavRow(
                    title = "Organise",
                    subtitle = "Smart playlists, folders, tags, duplicates, backup",
                    onClick = { navController.navigate("settings/library/organise") },
                    divider = false,
                )
            }
        }

        item(key = "device") {
            SettingsSection(title = "On this device") {
                SettingsToggleRow(
                    title = "Show downloads with device songs",
                    subtitle = "Merges Downloaded into On This Device",
                    checked = combineDownloads,
                    onCheckedChange = { combineDownloads = it },
                )
                SettingsToggleRow(
                    title = "Find missing covers online",
                    checked = coversOnline,
                    onCheckedChange = { coversOnline = it },
                )
                SettingsNavRow(
                    title = "Music sources",
                    subtitle = "Folders and file types",
                    onClick = { navController.navigate("settings/library/sources") },
                    divider = false,
                )
            }
        }

        item(key = "tail") { SettingsTailSpace() }
    }
}
