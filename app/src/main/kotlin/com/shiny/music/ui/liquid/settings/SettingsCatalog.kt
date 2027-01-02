package com.shiny.music.ui.liquid.settings

/**
 * What Shiny's settings search can find.
 *
 * One entry per setting that actually exists, naming the page it lives on. The list it
 * replaces was generated: it indexed dialog body text as if it were a setting, described
 * a third of its entries as "Manage <the setting's own name> settings", and sent fifteen
 * results to `settings/privacy`, a route that was never registered.
 *
 * The rule for this file: an entry may only name a row that is on screen somewhere, and
 * `route` must be a destination in `navigationBuilder`. If a row is removed, its entry
 * goes with it.
 */
data class SettingsEntry(
    val title: String,
    val page: String,
    val route: String,
    val keywords: String = "",
)

fun settingsCatalog(): List<SettingsEntry> = listOf(
    // Playback
    SettingsEntry("Data Saver", "Playback", "settings/player", "mobile data saving offline"),
    SettingsEntry("Prepare the next song", "Playback", "settings/player", "preload buffer cache next"),
    SettingsEntry("Restore the queue", "Playback", "settings/player", "persistent queue resume"),
    SettingsEntry("Remember shuffle and repeat", "Playback", "settings/player", "shuffle repeat"),
    SettingsEntry("Keep shuffle on across queues", "Playback", "settings/player", "shuffle"),
    SettingsEntry("Shuffle the whole playlist", "Playback", "settings/player", "shuffle playlist album"),
    SettingsEntry("Never queue the same song twice", "Playback", "settings/player", "duplicate queue"),
    SettingsEntry("Line up similar music", "Playback", "settings/player", "autoplay similar radio"),
    SettingsEntry("Stop adding songs on Repeat All", "Playback", "settings/player", "repeat load more"),
    SettingsEntry("Saved sessions", "Playback", "settings/player", "listening sessions queue tabs limit"),
    SettingsEntry("Preview length", "Playback", "settings/player", "song preview seconds listen"),
    SettingsEntry("Skip tracks that fail", "Playback", "settings/player", "error skip"),
    SettingsEntry("Stop when Shiny is swiped away", "Playback", "settings/player", "task clear close recents"),
    SettingsEntry("Audio", "Audio", "settings/audio", "audio eq equaliser equalizer sound effects crossfade transition"),
    SettingsEntry("Equaliser", "Audio", "settings/equalizer", "eq equalizer bass treble bands parametric presets preamp headroom"),
    SettingsEntry("Effects", "Audio", "settings/audio/effects", "audio effects fx 8d reverb loudness boost punch spatial crossfeed mono slowed nightcore speed pitch"),
    SettingsEntry("Crossfade", "Audio", "settings/audio/transition", "crossfade fade mix transition blend overlap gapless curve auto smart"),
    SettingsEntry("Prefer lossless", "Audio", "settings/audio", "lossless audio flac local music audio quality hi res losseless looseless"),
    SettingsEntry("Online lossless", "Audio", "settings/audio", "lossless streaming metered mobile data archive commons automatic switch"),
    SettingsEntry("Lossless sources", "Audio", "settings/player/sources", "flac alac addon addons js module pack quickjs manifest json providers api subsonic opensubsonic navidrome jellyfin priority timeout server lan usb dac bit perfect hi res quality ceiling cooldown"),
    SettingsEntry("Allow metered networks", "Audio", "settings/audio", "lossless flac mobile data"),
    SettingsEntry("JioSaavn 320 kbps", "Audio", "settings/audio", "jiosaavn saavn 320 320kbps aac high quality stream"),
    SettingsEntry("Volume levelling", "Audio", "settings/audio", "normalisation normalization loudness gain"),
    SettingsEntry("Skip silence", "Audio", "settings/audio", "quiet gaps"),
    SettingsEntry("Crossfade length", "Audio", "settings/audio/transition", "seconds duration"),
    SettingsEntry("Keep album tracks gapless", "Audio", "settings/audio/transition", "gapless album"),
    SettingsEntry("Audio offload", "Audio", "settings/audio", "battery dsp"),
    SettingsEntry("Pause when muted", "Audio", "settings/audio", "mute volume"),
    SettingsEntry("Resume when Bluetooth connects", "Audio", "settings/audio", "bluetooth headphones"),
    SettingsEntry("Show audio quality", "Audio", "settings/audio", "codec bitrate badge pill now playing"),
    SettingsEntry("Skip silence instantly", "Audio", "settings/audio", "quiet gaps"),
    SettingsEntry("Bit-perfect USB output", "Audio", "settings/audio", "usb dac bit perfect output hi res"),

    SettingsEntry("Lock Screen", "Lock Screen", "settings/lockscreen", "lock screen lockscreen clock glass stretch cover vinyl lyrics minimal wallpaper photo aod date battery alarm full screen player customise"),

    // Customise
    SettingsEntry("Customise", "Customise", "settings/customize", "customize customise personalise cover rounding animation gestures swipe player bars"),
    SettingsEntry("Themes", "Customise", "settings/customize", "theme themes amoled black liquid glass minimal futuristic custom colours background accent"),
    SettingsEntry("Home styles", "Customise", "settings/customize", "home styles minimal hop in showcase quick play shortcuts"),
    SettingsEntry("Home screen", "Customise", "settings/customize", "home screen sections shelves rows show hide choose what appears because you like more like because you listen to new from your artists rediscover your playlists drag reorder arrange try something new history"),
    SettingsEntry("Playlist styles", "Customise", "settings/customize", "playlist styles flow classic minimal header"),
    SettingsEntry("Player styles", "Customise", "settings/customize", "player styles shiny soft turntable poster timeline lyrics video bedside clock editor customize"),
    SettingsEntry("Song lists", "Customise", "settings/customize", "song lists songs recently added liked history downloaded stack carousel posters cards records spiral ribbon pills 3d pinch fan list rows"),
    SettingsEntry("Cover rounding", "Customise", "settings/customize", "square rounded corner radius px cover artwork thumbnail"),
    SettingsEntry("Blur", "Customise", "settings/customize", "blur glass frosted liquid glass"),
    SettingsEntry("Progressive blur", "Customise", "settings/customize", "progressive flat blur gradient header"),
    SettingsEntry("Blur quality", "Customise", "settings/customize", "blur quality low high downsample resolution"),
    SettingsEntry("Blur strength", "Customise", "settings/customize", "blur strength radius px intensity"),
    SettingsEntry("Element blur", "Customise", "settings/customize", "element blur lyrics glow cover zoom titles menus page swipes"),
    SettingsEntry("Animations", "Customise", "settings/customize", "animation motion transitions off reduce disable"),
    SettingsEntry("Animation speed", "Customise", "settings/customize", "faster slower duration scale motion speed"),
    SettingsEntry("Lyrics", "Customise", "settings/customize", "single line cards spring breathing syllable parallax duet voice colour tap word seek bar lock screen widget lyrics animation style shiny rise calm plain glow wave"),
    SettingsEntry("Swipe songs in lists", "Customise", "settings/customize", "gesture slide song row enable disable toggle list"),
    SettingsEntry("Swipe right", "Customise", "settings/customize", "gesture slide song row library queue download play next playlist details"),
    SettingsEntry("Swipe left", "Customise", "settings/customize", "gesture slide song row library queue download play next playlist details"),
    SettingsEntry("Swipe down anywhere to close", "Customise", "settings/customize", "player close dismiss swipe down pull gesture anywhere"),
    SettingsEntry("Top bar on player", "Customise", "settings/customize", "status bar clock battery hide player top"),
    SettingsEntry("Bottom bar on player", "Customise", "settings/customize", "navigation bar nav buttons gesture handle hide player bottom"),

    // Appearance
    SettingsEntry("Player style", "Appearance", "settings/appearance", "now playing player look style edge-to-edge artwork flat controls"),
    SettingsEntry("Experience", "Appearance", "settings/appearance", "preset minimal balanced immersive style look"),
    SettingsEntry("Light or dark", "Appearance", "settings/appearance", "appearance light dark automatic theme mode"),
    SettingsEntry("AMOLED black", "Appearance", "settings/appearance", "amoled oled pure true black theme"),
    SettingsEntry("Accent colour", "Appearance", "settings/appearance", "accent tint colour color theme artwork dynamic monochrome mono graphite custom"),
    SettingsEntry("Artwork", "Appearance", "settings/appearance", "now playing cover square card immersive artwork presentation poster full screen fullscreen animated portrait edge to edge"),
    SettingsEntry("Atmosphere", "Appearance", "settings/appearance", "now playing background artwork colour color depth immersive soft"),
    SettingsEntry("Artwork glow", "Appearance", "settings/appearance", "glow bloom halo light ambient cover"),
    SettingsEntry("Material", "Appearance", "settings/appearance", "glass liquid blur frosted clear solid surfaces"),
    SettingsEntry("Artwork motion", "Appearance", "settings/appearance", "living breathing animation cover drift motion"),
    SettingsEntry("Page transitions", "Appearance", "settings/appearance", "animation navigation slide fade instant motion"),
    SettingsEntry("Interface size", "Appearance", "settings/appearance", "density compact dense large comfortable size scale zoom"),
    SettingsEntry("Crop artwork to square", "Appearance", "settings/appearance", "crop cover thumbnail"),
    SettingsEntry("High refresh rate", "App Behaviour", "settings/behaviour", "120hz smooth display"),
    SettingsEntry("Haptics", "App Behaviour", "settings/behaviour", "vibration feedback"),
    SettingsEntry("Reset appearance", "Appearance", "settings/appearance", "restore default original look"),

    // Now Playing
    SettingsEntry("Animated covers", "Now Playing", "settings/now_playing", "canvas motion video artwork"),
    SettingsEntry("Volume slider", "Now Playing", "settings/now_playing", "volume"),
    SettingsEntry("Keep screen on while playing", "App Behaviour", "settings/behaviour", "awake display screen"),
    SettingsEntry("Keep the screen on", "Now Playing", "settings/now_playing", "screen awake"),

    // Library & Home
    SettingsEntry("Open Shiny on", "Library & Home", "settings/library", "default tab start home library"),
    SettingsEntry("Listen Together tab", "Library & Home", "settings/library", "tab bar together"),
    SettingsEntry("Recommendations", "Library & Home", "settings/recommendations", "style discovery comfort adventure taste personal"),
    SettingsEntry("Hidden and not interested", "Recommendations", "settings/recommendations/hidden", "hide artist block song undo feedback"),
    SettingsEntry("Artists you love", "Recommendations", "settings/recommendations/artists", "pick choose favourite onboarding"),
    SettingsEntry("How it's doing", "Recommendations", "settings/recommendations/quality", "metrics diagnostics skip rate"),
    SettingsEntry("Pinned shelf", "Library & Home", "settings/library", "home speed dial pinned"),
    SettingsEntry("Charts", "Library & Home", "settings/library/charts", "home charts country region location top 100 global youtube trends"),
    SettingsEntry("Global chart too", "Library & Home", "settings/library/charts", "home charts global worldwide"),
    SettingsEntry("Top list length", "Library & Home", "settings/library", "my top songs count"),
    SettingsEntry("Grid size", "Library & Home", "settings/library", "grid tiles large small"),
    SettingsEntry("Swipe a song row", "Library & Home", "settings/library", "swipe queue play next gesture"),
    SettingsEntry("Show downloads with device songs", "Library & Home", "settings/library", "downloaded on this device local combine merge together hide"),
    SettingsEntry("Find missing covers online", "Library & Home", "settings/library", "artwork thumbnail cover local files missing"),
    SettingsEntry("Music sources", "Library & Home", "settings/library/sources","local device folders whatsapp recordings ringtones scan exclude include"),

    SettingsEntry("Smart playlists", "Organise", "settings/library/organise/smart", "organise automatic rules auto playlist"),
    SettingsEntry("Playlist folders", "Organise", "settings/library/organise/folders", "organise group folder"),
    SettingsEntry("Browse by genre and decade", "Organise", "settings/library/organise/browse", "organise genre year decade"),
    SettingsEntry("Edit song tags", "Organise", "settings/library/organise/tags", "organise tag editor metadata title artist album cover"),
    SettingsEntry("Duplicate songs", "Organise", "settings/library/organise/duplicates", "organise duplicate copies clean"),
    SettingsEntry("Find missing details", "Organise", "settings/library/organise", "organise metadata genre year artwork cover automatic"),
    SettingsEntry("Back up playlists", "Organise", "settings/library/organise", "organise backup restore export import playlists"),

    // Downloads & Storage
    SettingsEntry("Download folder", "Downloads & Storage", "settings/storage", "download location folder directory sd card external"),
    SettingsEntry("Downloaded songs", "Downloads & Storage", "settings/storage", "downloads offline size move"),
    SettingsEntry("Song cache", "Downloads & Storage", "settings/storage", "cache limit size"),
    SettingsEntry("Artwork cache", "Downloads & Storage", "settings/storage", "image cache covers"),
    SettingsEntry("Download liked songs", "Downloads & Storage", "settings/storage", "auto download like"),
    SettingsEntry("Remove all downloads", "Downloads & Storage", "settings/storage", "clear delete downloads"),
    SettingsEntry("Clear song cache", "Downloads & Storage", "settings/storage", "clear cache"),
    SettingsEntry("Clear artwork cache", "Downloads & Storage", "settings/storage", "clear image cache"),

    // Content
    SettingsEntry("Content language", "Content", "settings/content", "language region"),
    SettingsEntry("Content country", "Content", "settings/content", "country region"),
    SettingsEntry("App language", "Content", "settings/content", "language locale"),
    SettingsEntry("Proxy", "Content", "settings/content", "proxy network"),
    SettingsEntry("Quick picks", "Content", "settings/content", "home quick picks"),

    // Connections
    SettingsEntry("Account", "Account", "settings/account", "google youtube sign in"),
    SettingsEntry("ListenBrainz", "Account", "settings/account", "scrobble listenbrainz"),
    SettingsEntry("Import from Spotify", "Integrations", "settings/spotify_import", "spotify import playlists"),
    SettingsEntry("Spotify mixes on Home", "Library & Home", "settings/library", "spotify daily mix discover weekly release radar home"),
    SettingsEntry("Backup & Restore", "Backup & Restore", "settings/backup_restore", "backup restore save settings"),
    SettingsEntry("Import playlists", "Import", "settings/import", "import playlist link csv m3u apple music deezer youtube spotify transfer move file"),
    SettingsEntry("Import listening history", "Import", "settings/import", "history stats import spotify extended streaming takeout youtube bitchord backup"),
    SettingsEntry("Shiny Social", "Social", "settings/social", "friends profile sharing"),
    SettingsEntry("Discord", "Social", "settings/discord", "discord rich presence listen along"),
    SettingsEntry("Listen Together", "Listen Together", "settings/together", "together session jam room sync party invite code"),
    SettingsEntry("Headphone delay", "Listen Together", "settings/together", "bluetooth latency sync delay together"),
    SettingsEntry("Listen Together server", "Listen Together", "settings/together", "together server self host workers"),

    // Privacy
    SettingsEntry("Pause listening history", "Privacy", "settings/privacy", "history pause private"),
    SettingsEntry("Count a listen after", "Privacy", "settings/privacy", "history duration threshold"),
    SettingsEntry("Clear listening history", "Privacy", "settings/privacy", "clear history"),
    SettingsEntry("Pause search history", "Privacy", "settings/privacy", "search history"),
    SettingsEntry("Clear search history", "Privacy", "settings/privacy", "clear search"),

    // Supported links
    SettingsEntry("Supported links", "Supported links", "settings/supported_links", "open by default youtube links deep link browser"),

    // About
    SettingsEntry("Check for updates", "About", "settings/about", "update version upgrade"),
    SettingsEntry("Automatic updates", "About", "settings/about", "auto update check"),
    SettingsEntry("Update notifications", "About", "settings/about", "notify update"),
    SettingsEntry("What's New", "About", "settings/changelog", "changelog release notes version"),
) + if (SettingsVisibility.LYRICS) {
    listOf(
        SettingsEntry("Prepare its lyrics too", "Playback", "settings/player", "preload lyrics"),
        SettingsEntry("Fill word by word", "Lyrics", "settings/lyrics", "karaoke word timing sync"),
        SettingsEntry("Pronunciation", "Lyrics", "settings/content/romanization", "romanisation romaji pinyin cyrillic"),
        SettingsEntry("Lyrics sources", "Lyrics", "settings/content", "providers lrclib kugou"),
        SettingsEntry("Lyrics providers", "Content", "settings/content", "lrclib kugou lyrics source"),
    )
} else {
    emptyList()
} + if (SettingsVisibility.PLAYBACK_LOGS) {
    listOf(SettingsEntry("Playback logs", "Content", "settings/content", "logs debug"))
} else {
    emptyList()
} + if (SettingsVisibility.ADVANCED) {
    listOf(
        SettingsEntry("Stream resolver", "Advanced", "settings/advanced", "playback engine newpipe decipher stream"),
        SettingsEntry("Block screenshots", "Advanced", "settings/advanced", "screenshot secure privacy app switcher"),
    )
} else {
    emptyList()
} + if (com.shiny.music.BuildConfig.DEBUG) {
    // Endpoint diagnostics are only on screen in debug builds.
    listOf(SettingsEntry("Service status", "Content", "uptime", "uptime status servers diagnostics"))
} else {
    emptyList()
}

/** Matches a query against a setting's name, its page and its keywords. */
fun List<SettingsEntry>.search(query: String): List<SettingsEntry> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    val terms = q.split(Regex("\\s+"))
    return mapNotNull { entry ->
        val title = entry.title.lowercase()
        val words = "$title " + entry.page.lowercase() + " " + entry.keywords.lowercase()
        if (!terms.all { it in words }) return@mapNotNull null
        val rank = when {
            title == q -> 0
            title.startsWith(q) -> 1
            q in title -> 2
            terms.all { it in title } -> 3
            else -> 4
        }
        entry to rank
    }.sortedBy { it.second }.map { it.first }
}
