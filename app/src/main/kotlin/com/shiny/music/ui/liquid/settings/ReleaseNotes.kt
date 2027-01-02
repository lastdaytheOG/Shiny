package com.shiny.music.ui.liquid.settings

data class Release(
    val version: String,
    val date: String?,
    val summary: String?,
    val featured: List<Highlight> = emptyList(),
    val new: List<String> = emptyList(),
    val improved: List<String> = emptyList(),
    val fixed: List<String> = emptyList(),
)

data class Highlight(val title: String, val text: String, val route: String? = null)

/**
 * Release history shipped with the app. The list is sorted here so adding a future release
 * cannot accidentally put an older release above it in What's New.
 */
val ShinyReleases: List<Release> = sortReleaseHistory(listOf(
    Release(
        version = "1.4.6",
        date = null,
        summary = "Switch between listening sessions, preview songs and find the recording you want.",
        featured = listOf(
            Highlight("Queue sessions", "Save separate queues and resume each one where you left off."),
            Highlight("Song preview", "Choose Preview from a song menu to listen without replacing your queue."),
        ),
        improved = listOf(
            "Search enabled music sources and choose a preferred recording.",
            "Add compatible modules and packs using public GitHub links.",
            "Shiny checks singer credits and explicit labels to reduce wrong matches.",
            "Songs often start right away in their better version when a music source has one.",
        ),
        fixed = listOf(
            "Songs switch to the better version soon after Shiny finds it, instead of staying on the first one.",
            "Apple Lossless files that were refused before now play from your music sources.",
            "Fixed a rare crash when add-on modules searched at the same time.",
        ),
    ),
    Release(
        version = "1.4.5",
        date = null,
        summary = "Make Home your own and find music faster across Library and Search.",
        featured = listOf(
            Highlight("Arrange your Home", "Drag New from your artists, Rediscover and Your playlists into place for each Home style.", "settings/customize"),
            Highlight("Your listening history", "Manage search history and listening history in Privacy.", "settings/privacy"),
        ),
        improved = listOf(
            "Browse playlists, albums, artists and songs from the Library tabs.",
            "The mini player collapses while scrolling. Tap the compact bar to show the controls.",
            "Find audio, customisation and privacy controls directly in Settings.",
        ),
        fixed = listOf("Library searches stay in your library when you submit a query."),
    ),
    Release(
        version = "1.4.2",
        date = null,
        summary = "Updates now download straight from the website, so an old version can't come back.",
        new = listOf(
            "Shiny can show you an important message from the developer, once, when you open the app.",
        ),
        improved = listOf(
            "Update opens the download on shinymusic.in. Shiny no longer needs permission to install apps.",
            "If Shiny can't check for updates, you can still download the newest version from the website.",
        ),
        fixed = listOf(
            "Updating from About no longer installs the old version again and again.",
            "The old update file is removed, which frees about 60 MB.",
        ),
    ),
    Release(
        version = "1.4.1",
        date = null,
        summary = "A better lock screen, every top song in Listening Stats, and fixes for eight crashes.",
        new = listOf(
            "Hide the clock on any lock screen layout, each on its own.",
            "Top Songs in Listening Stats has a Show all button, so you can see every song and not only the first 10.",
        ),
        improved = listOf(
            "The Full Screen lock screen is redesigned: the cover fills the page, with the title and lyrics in the space below.",
            "Lock screen controls have more room, and Next shows the song's cover.",
            "The lock screen player tries again when the phone doesn't open it the first time, and keeps the layout you chose.",
        ),
        fixed = listOf(
            "Shiny opens again on Android 8 and 9.",
            "Home no longer crashes when the same genre row appears twice.",
            "The Ring player style no longer crashes on Android 8 to 11.",
            "The Ring Poster style and its preview no longer crash on Android 12 and older.",
            "Pressing play on a headset or in the notification no longer crashes Shiny when nothing can start.",
            "Opening an album from a song's menu no longer crashes after you rotate the phone.",
            "Fixed a crash when a pop-up opened just after its screen had closed.",
            "Long downloads no longer crash Shiny on Android 15 and newer. Unfinished downloads continue when you open the app.",
        ),
    ),
    Release(
        version = "1.4.0",
        date = null,
        summary = "A lock screen player, imports from other music apps, your Recap, and a lighter, smoother app.",
        featured = listOf(
            Highlight("Lock screen player", "Five layouts with a glass clock, and an editor to make it yours.", "settings/lockscreen"),
            Highlight("Bring your music with you", "Import playlists and listening history from links, files and other apps.", "settings/import"),
            Highlight("Themes", "Whole looks with their own colours and corners. Save your own.", "settings/customize"),
            Highlight("Audio", "Every sound setting in one place, with lossless playback and ReplayGain.", "settings/audio"),
        ),
        new = listOf(
            "Recap tells the story of your listening, from your profile page.",
            "Lossless playback from the files on your phone or your own music server.",
            "Smart playlists, folders, a tag editor, a duplicate finder and playlist backup.",
            "Lyrics effects, text sizes, fonts and colours, and a lyrics widget.",
            "Make a ringtone from any part of a song and hear it before you save it.",
        ),
        improved = listOf(
            "Shiny uses less memory and battery when it's in the background, and does less work while a menu is open.",
            "The Turntable and Dial players are rebuilt, and every song can use Poster or Full screen artwork.",
            "Listen Together keeps time better, with a clearer queue and new pages.",
            "Radio and Autoplay stop repeating songs you just heard, and follow your taste.",
            "Smart Blend moves between songs in time with the music.",
            "Import and audio source pages are simpler, with less text.",
        ),
        fixed = listOf(
            "Update notifications arrive more reliably, and a dot shows in Settings and About when a new version is ready.",
            "Search and radio keep working when YouTube refuses an old sign-in.",
            "The lock screen player no longer asks for a setting your phone doesn't have, and closes after a fingerprint unlock.",
            "More songs are found in high quality, without mixing in live or remix versions.",
            "Music no longer stutters when you switch apps, and lyrics fit when the phone is sideways.",
        ),
    ),
    Release(
        version = "1.3.3",
        date = null,
        summary = "A more personal Home, a new Audio studio, and a smoother way to find and play music.",
        featured = listOf(
            Highlight("Your listening profile", "Replay your last 12 songs and compare your top 10 by listening time.", "settings/profile"),
            Highlight("Audio studio", "Shape your sound with a parametric or 10-band EQ, effects and crossfade controls.", "settings/audio"),
            Highlight("Home, your way", "Choose Minimal, hide or reorder sections, and keep the layout that suits you.", "settings/customize"),
            Highlight("YouTube Music sync", "Check sync status or refresh your library manually.", "settings/youtube"),
        ),
        new = listOf(
            "Set a song as your ringtone by choosing a 15-second excerpt.",
            "Browse compatible song lists in the interactive Spiral style.",
            "Tune a 10-band or parametric equaliser, audio effects and crossfade transitions in the Audio hub.",
        ),
        improved = listOf(
            "Home, Discover, Library, Search, Now Playing, Settings and Customisation have clearer layouts and more considered motion.",
            "Reorder or hide Home sections, swipe through player styles, and preview the turntable before selecting it.",
            "Search and first launch make useful actions easier to find. Discover puts trending music up front.",
            "The mini-player responds to a horizontal flick to skip and an upward swipe to open Now Playing.",
            "Playback can start from a verified stream while song details load, and partially downloaded tracks can preload.",
            "Unneeded off-screen animation, repeated drawing and background work are reduced to keep the interface responsive.",
            "YouTube Music sync shows progress and retry status, and incomplete results no longer count as a successful refresh.",
        ),
        fixed = listOf(
            "Choose a version filters out unrelated artists with the same song title and no longer stays stuck loading.",
            "A failed or incomplete YouTube Music sync can be retried without reconciling partial results into your library.",
            "Listening stats avoid counting repeated plays as separate entries for the same song on the same day.",
            "Ringtone conversion reports progress and completes without leaving its loading dialog running indefinitely.",
            "Fixed reported crashes in playback sessions, downloads, update notifications, Spotify sign-in and artist navigation.",
        ),
    ),
    Release(
        version = "1.3.0",
        date = null,
        summary = "More accurate version choices for songs with common titles.",
        fixed = listOf(
            "Choose a version now filters out same-title tracks by unrelated artists, while keeping remasters, live takes and edits by the matching artist.",
        ),
    ),
    Release(
        version = "1.2.8",
        date = null,
        summary = "Downloads that keep their covers offline, Autoplay without a connection, and your full Top Songs list.",
        new = listOf(
            "Top Songs in Listening Stats opens the full list, with how many times you played each song.",
            "Autoplay keeps going without a connection, using your downloaded and on-device songs, same artist first.",
        ),
        improved = listOf(
            "Downloaded songs keep their covers, even offline and after a phone cleaner empties storage.",
            "Less battery use while music plays with a Shiny widget on the home screen.",
            "Simpler Settings: shorter text in Downloads & Storage, Library & Home, Now Playing and Playback, and Advanced is hidden.",
        ),
        fixed = listOf(
            "Song counts on Home and in Library now match the Liked and Downloaded pages.",
            "Signing in to YouTube no longer starts over on some phones.",
            "Lists say \"1 song\" instead of \"1 songs\".",
        ),
    ),
    Release(
        version = "1.2.7",
        date = null,
        summary = "A calmer, roomier queue, and playlists that play all the way through.",
        new = listOf(
            "Redesigned Up Next: one list with the song playing now highlighted, songs you've played above it and what's next below.",
            "Queue mode gives the list the whole screen on a dark background, with play and pause in the header.",
            "Every song in the queue has a menu with Play Next, Remove from Queue and Clear upcoming songs, and you can undo a removal or a clear.",
        ),
        improved = listOf(
            "Long playlists now load in full, even with Autoplay off, instead of stopping after 50 songs.",
            "Shuffle keeps its order when songs are added, and stays in sync as more of a playlist loads.",
            "Shuffle, Repeat and Autoplay sit together at the top of the queue, with clear labels.",
            "Long queues show their songs a page at a time, so the queue opens quickly.",
            "Reorder songs by long-pressing and dragging them.",
        ),
        fixed = listOf(
            "Songs were sometimes skipped or played twice when you started a playlist while it was still loading.",
            "The queue could show the same songs twice for a moment after you picked a song.",
        ),
    ),
    Release(
        version = "1.2.6",
        date = null,
        summary = "A cleaner Home and more dependable playback controls.",
        improved = listOf(
            "Cleaner Home: the Your Week summary, Surprise Me card, and mood-selection section are gone.",
            "Improved Shuffle: shuffle behavior and queue synchronization are more reliable.",
            "Better Repeat Controls: repeat-mode handling is more consistent while tracks finish or change.",
            "Autoplay Improvements: automatic track selection and playback behavior are more dependable.",
            "Queue Improvements: playback modes and queue controls stay synchronized.",
        ),
    ),
    Release(
        version = "1.2.5",
        date = null,
        summary = "A rebuilt Shiny: a new design on every screen, friends and Discord, and an appearance you can make your own.",
        featured = listOf(
            Highlight(
                title = "A new look, everywhere",
                text = "Home, Library, Search, Now Playing and Settings were rebuilt with one design, " +
                    "from the type to the way pages move.",
            ),
            Highlight(
                title = "Listen with friends",
                text = "Add friends, see what they're playing, share a profile page, and let people " +
                    "listen along from your Discord status.",
            ),
            Highlight(
                title = "Appearance, your way",
                text = "Atmosphere, artwork glow, accent colour, material, page transitions and " +
                    "interface size, with a live preview as you change them.",
            ),
        ),
        new = listOf(
            "Home learns from your very first play, instead of waiting until you've listened to 12 songs.",
            "Charts follow your country, taken from your mobile network. Pick another country or the global chart in Settings → Library & Home.",
            "Smart Shuffle for your downloaded songs.",
            "Music sources: choose which folders count as music. Voice notes, recordings and system sounds are left out.",
            "Choose a download folder, so downloads stop taking up Shiny's own storage.",
            "Export songs on your device as MP3, then share them with any app.",
        ),
        improved = listOf(
            "Shiny opens faster, and songs start playing sooner.",
            "Crossfade waits until the next song is ready, so a transition never stalls part-way.",
            "Song details only show what a song actually has.",
            "Privacy, Downloads & Storage and About are simpler and clearer.",
        ),
        fixed = listOf(
            "Lyrics stay in time after you seek.",
            "Songs you'd already played no longer download again every time Shiny restarts.",
            "Opening a song from another app no longer gets replaced by your previous queue.",
            "The first song of a new queue now gets the next one ready in time.",
        ),
    ),
))

internal fun sortReleaseHistory(releases: List<Release>): List<Release> =
    releases.sortedWith(Comparator { left, right ->
        compareVersionKeys(right.version.releaseVersionKey(), left.version.releaseVersionKey())
    })

private fun String.releaseVersionKey(): List<Int> =
    removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }

private fun compareVersionKeys(left: List<Int>, right: List<Int>): Int {
    val length = maxOf(left.size, right.size)
    for (index in 0 until length) {
        val comparison = left.getOrElse(index) { 0 }.compareTo(right.getOrElse(index) { 0 })
        if (comparison != 0) return comparison
    }
    return 0
}
