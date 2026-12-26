package com.shiny.music.ui.liquid.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidPrefs
import com.shiny.music.ui.liquid.appearance.ArtworkPresentation
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.customize.CustomizeLook
import com.shiny.music.ui.liquid.customize.LocalPreviewArtist
import com.shiny.music.ui.liquid.customize.LocalPreviewArtwork
import com.shiny.music.ui.liquid.customize.LocalPreviewTitle
import com.shiny.music.ui.liquid.customize.PlayerStyle
import com.shiny.music.ui.liquid.customize.PlayerStylePrefs
import com.shiny.music.ui.liquid.customize.PlayerStyleTiles
import com.shiny.music.ui.liquid.customize.choosePlayerStyle
import com.shiny.music.ui.liquid.customize.rememberPlayerStyle
import com.shiny.music.ui.liquid.player.studio.PlayerStudioRequests
import com.shiny.music.utils.dataStore
import com.shiny.music.utils.rememberEnumPreference
import com.shiny.music.utils.rememberPreference
import kotlinx.coroutines.launch

@Composable
fun PlayerStylesScreen(navController: NavController) {
    val style by rememberPlayerStyle()
    val connection = LocalPlayerConnection.current
    val metadata = connection?.mediaMetadata?.collectAsState()?.value
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val instant = rememberReducedMotion() || !CustomizeLook.animations
    CompositionLocalProvider(
        LocalPreviewArtwork provides metadata?.thumbnailUrl,
        LocalPreviewTitle provides (metadata?.title ?: "Shiny Music"),
        LocalPreviewArtist provides metadata?.artists?.joinToString { it.name }.orEmpty(),
    ) {
        SettingsPage(title = "Player styles", navController = navController, background = Liquid.colors.background) {
            item("gallery") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    PlayerStyleTiles(
                        selected = style,
                        modifier = Modifier.widthIn(max = 600.dp),
                        onSelect = { choice -> scope.launch { context.dataStore.edit { it.choosePlayerStyle(choice) } } },
                        onEdit = if (metadata != null && connection?.player?.currentMediaItem != null) {
                            { PlayerStudioRequests.request() }
                        } else null,
                        options = { focused ->
                            AnimatedContent(
                                targetState = focused,
                                transitionSpec = {
                                    (fadeIn(tween(if (instant) 0 else 180)) togetherWith
                                        fadeOut(tween(if (instant) 0 else 100))).using(null)
                                },
                                label = "playerOptions",
                            ) { current ->
                                Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                                    StyleOptions(current, navController)
                                }
                            }
                        },
                    )
                }
            }
            item("tail") { SettingsTailSpace() }
        }
    }
}

@Composable
private fun StyleOptions(style: PlayerStyle, navController: NavController) {
    when (style) {
        PlayerStyle.Shiny -> {
            var volume by rememberPreference(LiquidPrefs.ShowVolume, true)
            var breathe by rememberPreference(LiquidPrefs.ArtworkBreathe, true)
            var artwork by rememberEnumPreference(LiquidPrefs.ArtworkPresentation, ArtworkPresentation.Card)
            Column {
                SettingsSegmentedRow(
                    title = "Artwork",
                    subtitle = artwork.blurb,
                    options = ArtworkPresentation.entries,
                    selected = artwork,
                    label = { it.title },
                    onSelect = { artwork = it },
                )
                SettingsToggleRow(
                    title = "Volume slider",
                    checked = volume,
                    onCheckedChange = { volume = it },
                )
                SettingsToggleRow(
                    title = "Cover breathes",
                    checked = breathe,
                    onCheckedChange = { breathe = it },
                )
                SettingsNavRow(
                    title = "More in Appearance",
                    onClick = { navController.navigate("settings/appearance") },
                    divider = false,
                )
            }
        }
        PlayerStyle.Turntable -> {
            var spin by rememberPreference(PlayerStylePrefs.TurntableSpin, true)
            var armSeeks by rememberPreference(PlayerStylePrefs.TurntableArmSeeks, true)
            Column {
                SettingsToggleRow(
                    title = "Record spins",
                    checked = spin,
                    onCheckedChange = { spin = it },
                )
                SettingsToggleRow(
                    title = "Drag the arm to seek",
                    checked = armSeeks,
                    onCheckedChange = { armSeeks = it },
                    divider = false,
                )
            }
        }
        PlayerStyle.PosterRing, PlayerStyle.Dial -> Unit
        PlayerStyle.Poster -> {
            var words by rememberPreference(PlayerStylePrefs.PosterWords, true)
            Column {
                SettingsToggleRow(
                    title = "Sing the words",
                    checked = words,
                    onCheckedChange = { words = it },
                    divider = false,
                )
            }
        }
        PlayerStyle.Bedside, PlayerStyle.BedsideTiles -> {
            var h24 by rememberPreference(PlayerStylePrefs.Bedside24h, false)
            var seconds by rememberPreference(PlayerStylePrefs.BedsideSeconds, false)
            var night by rememberPreference(PlayerStylePrefs.BedsideNight, true)
            var awake by rememberPreference(PlayerStylePrefs.BedsideAwake, true)
            var clockTile by rememberPreference(PlayerStylePrefs.BedsideClockTile, true)
            Column {
                SettingsToggleRow(
                    title = "24-hour clock",
                    checked = h24,
                    onCheckedChange = { h24 = it },
                )
                SettingsToggleRow(
                    title = "Show seconds",
                    checked = seconds,
                    onCheckedChange = { seconds = it },
                )
                SettingsToggleRow(
                    title = "Night colours",
                    checked = night,
                    onCheckedChange = { night = it },
                )
                if (style == PlayerStyle.BedsideTiles) {
                    SettingsToggleRow(
                        title = "Clock tile",
                        checked = clockTile,
                        onCheckedChange = { clockTile = it },
                    )
                }
                SettingsToggleRow(
                    title = "Keep the screen on",
                    checked = awake,
                    onCheckedChange = { awake = it },
                    divider = false,
                )
            }
        }
    }
}
