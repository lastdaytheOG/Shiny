package com.shiny.music.ui.liquid.customize

import androidx.datastore.preferences.core.stringPreferencesKey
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
    YouTube("YouTube Music shelves"),
    Hits("All-time hits");

    fun parentFor(style: HomeStyle): HomePart? = if (library && style == HomeStyle.HopIn) Top else parent

    fun onByDefault(style: HomeStyle): Boolean = !library || style == HomeStyle.HopIn

    fun ownShownWith(changed: Set<String>, style: HomeStyle): Boolean = onByDefault(style) != (name in changed)

    fun shownWith(changed: Set<String>, style: HomeStyle): Boolean =
        (parentFor(style)?.shownWith(changed, style) ?: true) && ownShownWith(changed, style)

    fun isPinnedTop(style: HomeStyle): Boolean =
        this == Top && (style == HomeStyle.Hero || style == HomeStyle.Poster)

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
    fun order(style: HomeStyle) = stringPreferencesKey("customizeHomeOrder_${style.name}")

    fun defaultOrder(style: HomeStyle): List<HomePart> {
        val all = HomePart.entries
        val seen = HashSet<HomePart>(all.size)
        return buildList(all.size) {
            all.filter { it.parentFor(style) == null }.forEach { parent ->
                if (seen.add(parent)) add(parent)
                all.filter { it.parentFor(style) == parent }.forEach { child ->
                    if (seen.add(child)) add(child)
                }
            }
        }
    }

    fun decodeOrder(raw: String?, style: HomeStyle): List<HomePart> {
        val byName = HomePart.entries.associateBy { it.name }
        val parsed = raw.orEmpty()
            .split(',')
            .mapNotNull { token -> byName[token.trim()] }
            .distinct()
        val combined = parsed + HomePart.entries.filterNot { it in parsed }
        val rawTopParts = combined.filter { it.parentFor(style) == null }
        val topParts = if (style == HomeStyle.Hero || style == HomeStyle.Poster) {
            rawTopParts.filter { it == HomePart.Top } + rawTopParts.filterNot { it == HomePart.Top }
        } else {
            rawTopParts
        }
        return buildList(HomePart.entries.size) {
            topParts.forEach { parent ->
                add(parent)
                combined.filter { it.parentFor(style) == parent }.forEach(::add)
            }
        }
    }

    fun encodeOrder(parts: List<HomePart>): String = parts.joinToString(",") { it.name }

    fun topOrder(parts: List<HomePart>, style: HomeStyle): List<HomePart> =
        parts.filter { it.parentFor(style) == null }

    fun childOrder(parts: List<HomePart>, parent: HomePart, style: HomeStyle): List<HomePart> =
        parts.filter { it.parentFor(style) == parent }

    /**
     * Reorders [moving] onto [target]'s slot when both share the same parent level for [style].
     * Moving a parent section carries its attached child rows with it. The pinned Home header
     * stays first; dropping another section on it places that section immediately below it.
     */
    fun movePart(parts: List<HomePart>, moving: HomePart, target: HomePart, style: HomeStyle): List<HomePart> {
        if (moving == target) return parts
        if (moving.isPinnedTop(style)) return decodeOrder(encodeOrder(parts), style)
        val parent = moving.parentFor(style)
        if (target.isPinnedTop(style)) {
            if (parent != null) return parts
        } else if (parent != target.parentFor(style)) {
            return parts
        }
        val normalized = decodeOrder(encodeOrder(parts), style)
        if (parent != null) {
            val siblings = normalized.filter { it.parentFor(style) == parent }.toMutableList()
            val from = siblings.indexOf(moving)
            val to = siblings.indexOf(target)
            if (from < 0 || to < 0 || from == to) return normalized
            siblings.add(to, siblings.removeAt(from))
            val out = ArrayList<HomePart>(normalized.size)
            var insertedChildren = false
            normalized.forEach { item ->
                if (item.parentFor(style) == parent) {
                    if (!insertedChildren) {
                        out.addAll(siblings)
                        insertedChildren = true
                    }
                } else {
                    out.add(item)
                }
            }
            return out
        }
        val blocks = normalized.filter { it.parentFor(style) == null }.map { top ->
            listOf(top) + normalized.filter { it.parentFor(style) == top }
        }.toMutableList()
        val from = blocks.indexOfFirst { it.first() == moving }
        val to = if (target.isPinnedTop(style)) 1 else blocks.indexOfFirst { it.first() == target }
        if (from < 0 || to < 0 || from == to) return normalized
        blocks.add(to, blocks.removeAt(from))
        return blocks.flatten()
    }
}
