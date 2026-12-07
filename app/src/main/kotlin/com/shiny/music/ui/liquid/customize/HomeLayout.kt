package com.shiny.music.ui.liquid.customize

import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.shiny.music.home.RecRowKind

enum class HomePart(
    val title: String,
    private val library: Boolean = false,
    val parent: HomePart? = null,
) {
    Top("Top of Home"),
    LikedSongs("Liked Songs", library = true),
    Downloads("Downloads", library = true),
    OnDevice("On This Device", library = true),
    RecentlyAdded("Recently Added", library = true),
    RecentlyPlayed("Recently Played"),
    MostPlayed("Most Played"),
    Picks("Recommendations"),
    BecauseYouLike("Because you like", parent = Picks),
    MoreLike("More like", parent = Picks),
    BecauseYouListen("Because you listen to", parent = Picks),
    NewFromArtists("New from your artists", parent = Picks),
    TrySomethingNew("Try something new", parent = Picks),
    Community("From the community"),
    JumpBackIn("Jump Back In"),
    History("Listening history"),
    Artists("Artist List"),
    Playlists("Your playlists"),
    DontForget("Don't forget these songs"),
    MusicVideos("Music Videos for You"),
    YouTube("YouTube Music shelves"),
    Hits("All-time hits");

    fun parentFor(style: HomeStyle): HomePart? = if (library && style == HomeStyle.HopIn) Top else parent

    fun onByDefault(style: HomeStyle): Boolean = !library || style == HomeStyle.HopIn

    fun ownShownWith(changed: Set<String>, style: HomeStyle): Boolean = onByDefault(style) != (name in changed)

    fun shownWith(changed: Set<String>, style: HomeStyle): Boolean =
        (parentFor(style)?.shownWith(changed, style) ?: true) && ownShownWith(changed, style)

    fun label(style: HomeStyle): String = when {
        this == Top -> style.title
        this == History && style == HomeStyle.HopIn -> "History"
        else -> title
    }
}

fun RecRowKind.homePart(): HomePart = when (this) {
    RecRowKind.BecauseYouLike -> HomePart.BecauseYouLike
    RecRowKind.MoreLike -> HomePart.MoreLike
    RecRowKind.Genre -> HomePart.BecauseYouListen
    RecRowKind.NewGenre -> HomePart.TrySomethingNew
    RecRowKind.NewReleases -> HomePart.NewFromArtists
}

object HomeLayoutPrefs {
    fun changed(style: HomeStyle) = stringSetPreferencesKey("customizeHomeChanged_${style.name}")
}
