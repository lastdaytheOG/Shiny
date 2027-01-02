package com.shiny.music.ui.liquid.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import com.shiny.music.constants.AutoSkipNextOnErrorKey
import com.shiny.music.constants.DataSaverEnabledKey
import com.shiny.music.constants.DisableLoadMoreWhenRepeatAllKey
import com.shiny.music.constants.PersistentQueueKey
import com.shiny.music.constants.PersistentShuffleAcrossQueuesKey
import com.shiny.music.constants.PreloadLyricsEnabledKey
import com.shiny.music.constants.PreloadNextSongEnabledKey
import com.shiny.music.constants.PreventDuplicateTracksInQueueKey
import com.shiny.music.constants.RememberShuffleAndRepeatKey
import com.shiny.music.constants.ShufflePlaylistFirstKey
import com.shiny.music.constants.SimilarContent
import com.shiny.music.constants.StopMusicOnTaskClearKey
import com.shiny.music.utils.rememberPreference

@Composable
fun PlaybackSettingsScreen(navController: NavController) {
    var dataSaver by rememberPreference(DataSaverEnabledKey, false)

    var preload by rememberPreference(PreloadNextSongEnabledKey, true)
    var preloadLyrics by rememberPreference(PreloadLyricsEnabledKey, true)

    var persistentQueue by rememberPreference(PersistentQueueKey, true)
    var rememberShuffle by rememberPreference(RememberShuffleAndRepeatKey, true)
    var shuffleAcrossQueues by rememberPreference(PersistentShuffleAcrossQueuesKey, false)
    var shufflePlaylistFirst by rememberPreference(ShufflePlaylistFirstKey, false)
    var preventDuplicates by rememberPreference(PreventDuplicateTracksInQueueKey, false)
    var similarContent by rememberPreference(SimilarContent, true)
    var stopLoadingOnRepeatAll by rememberPreference(DisableLoadMoreWhenRepeatAllKey, false)

    var sessionLimit by rememberPreference(com.shiny.music.constants.ListeningSessionLimitKey, com.shiny.music.sessions.DEFAULT_SESSION_LIMIT)
    var previewSeconds by rememberPreference(com.shiny.music.constants.PreviewSecondsKey, com.shiny.music.preview.DEFAULT_PREVIEW_SECONDS)

    var skipOnError by rememberPreference(AutoSkipNextOnErrorKey, true)
    var stopOnTaskClear by rememberPreference(StopMusicOnTaskClearKey, false)

    SettingsPage(title = "Playback", navController = navController) {
        item(key = "data_saver") {
            SettingsSection(
                title = "Data",
            ) {
                SettingsToggleRow(
                    title = "Data Saver",
                    checked = dataSaver,
                    onCheckedChange = { dataSaver = it },
                    divider = false,
                )
            }
        }

        item(key = "up_next") {
            SettingsSection(title = "Up next") {
                SettingsToggleRow(
                    title = "Prepare the next song",
                    checked = preload,
                    onCheckedChange = { preload = it },
                    divider = preload && SettingsVisibility.LYRICS,
                )
                if (preload && SettingsVisibility.LYRICS) {
                    SettingsToggleRow(
                        title = "Prepare its lyrics too",
                        checked = preloadLyrics,
                        onCheckedChange = { preloadLyrics = it },
                        divider = false,
                    )
                }
            }
        }

        item(key = "queue") {
            SettingsSection(title = "Queue") {
                SettingsToggleRow(
                    title = "Restore the queue",
                    checked = persistentQueue,
                    onCheckedChange = { persistentQueue = it },
                )
                SettingsToggleRow(
                    title = "Remember shuffle and repeat",
                    checked = rememberShuffle,
                    onCheckedChange = { rememberShuffle = it },
                )
                SettingsToggleRow(
                    title = "Keep shuffle on across queues",
                    checked = shuffleAcrossQueues,
                    onCheckedChange = { shuffleAcrossQueues = it },
                )
                SettingsToggleRow(
                    title = "Shuffle the whole playlist",
                    subtitle = "Not from the song you tapped",
                    checked = shufflePlaylistFirst,
                    onCheckedChange = { shufflePlaylistFirst = it },
                )
                SettingsToggleRow(
                    title = "Never queue the same song twice",
                    checked = preventDuplicates,
                    onCheckedChange = { preventDuplicates = it },
                )
                SettingsToggleRow(
                    title = "Line up similar music",
                    subtitle = "When an album or playlist ends",
                    checked = similarContent,
                    onCheckedChange = { similarContent = it },
                )
                SettingsToggleRow(
                    title = "Stop adding songs on Repeat All",
                    checked = stopLoadingOnRepeatAll,
                    onCheckedChange = { stopLoadingOnRepeatAll = it },
                    divider = false,
                )
            }
        }

        item(key = "sessions") {
            SettingsSection(title = "Sessions and previews") {
                SettingsChoiceRow(
                    title = "Saved sessions",
                    subtitle = "How many listening sessions Shiny keeps",
                    options = listOf(4, 8, 12, 20),
                    selected = sessionLimit,
                    label = { "$it" },
                    onSelect = { sessionLimit = it },
                )
                SettingsChoiceRow(
                    title = "Preview length",
                    options = com.shiny.music.preview.PREVIEW_SECONDS,
                    selected = previewSeconds,
                    label = { "$it seconds" },
                    onSelect = { previewSeconds = it },
                    divider = false,
                )
            }
        }

        item(key = "behaviour") {
            SettingsSection(title = "Behaviour") {
                SettingsToggleRow(
                    title = "Skip tracks that fail",
                    checked = skipOnError,
                    onCheckedChange = { skipOnError = it },
                )
                SettingsToggleRow(
                    title = "Stop when Shiny is swiped away",
                    checked = stopOnTaskClear,
                    onCheckedChange = { stopOnTaskClear = it },
                    divider = false,
                )
            }
        }

        item(key = "tail") { SettingsTailSpace() }
    }
}
