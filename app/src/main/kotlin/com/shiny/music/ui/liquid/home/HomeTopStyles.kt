package com.shiny.music.ui.liquid.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.lerp
import com.shiny.music.constants.DataSaverEnabledKey
import com.shiny.music.ui.liquid.LocalPageCovered
import com.shiny.music.utils.rememberPreference
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.shiny.music.db.entities.RecSurface
import com.shiny.music.db.entities.Song
import com.shiny.music.home.ShortcutsSection
import com.shiny.music.playback.queues.PlaybackOrigin
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidActions
import com.shiny.music.ui.liquid.statusBarHeight
import com.shiny.music.ui.utils.resize

@Composable
internal fun ListenNowTop(
    title: String,
    mix: List<Song>,
    fallback: List<Song>,
    activeId: String?,
    playing: Boolean,
    hero: HomeHeroState,
    reduceMotion: Boolean,
    actions: LiquidActions,
) {
    val fromMix = mix.isNotEmpty()
    val songs = remember(mix, fallback) { (mix.ifEmpty { fallback }).distinctBy { it.id }.take(12) }
    if (songs.isEmpty()) return
    val origin = remember(fromMix) { if (fromMix) PlaybackOrigin(RecSurface.HomeMix) else null }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val covered by LocalPageCovered.current
    val focus by remember(grid, songs, activeId) {
        derivedStateOf {
            val first = grid.firstVisibleItemIndex.coerceIn(songs.indices)
            val column = first / 3 * 3
            val visible = songs.subList(column, minOf(column + 3, songs.size))
            visible.firstOrNull { it.id == activeId }?.thumbnailUrl
                ?: visible.firstNotNullOfOrNull { it.thumbnailUrl }
        }
    }
    CompactTop(focus, hero, reduceMotion) {
        HomeSectionTitle(title, topHeading = true)
        HomeTrackGrid(items = songs, key = { it.id }, state = grid) { song, index, modifier ->
            HomeTrackRow(
                songId = song.id,
                title = song.title,
                subtitle = song.artists.joinToString { it.name },
                artwork = song.thumbnailUrl?.resize(240, 240),
                isActive = song.id == activeId,
                onClick = {
                    if (!reduceMotion && !covered && !(song.id == activeId && playing)) {
                        scope.launch { hero.afterglow() }
                    }
                    if (song.id == activeId) actions.togglePlayPause()
                    else actions.playSongMix(title, songs, index, origin)
                },
                onLongClick = { actions.menu(song) },
                modifier = modifier,
            )
        }
    }
}

@Composable
internal fun HopInTop(
    title: String,
    section: ShortcutsSection,
    playingId: String?,
    glowFrom: String?,
    actions: LiquidActions,
    hero: HomeHeroState,
    reduceMotion: Boolean,
) {
    val covered by LocalPageCovered.current
    var previous by remember { androidx.compose.runtime.mutableStateOf(playingId) }
    LaunchedEffect(playingId, reduceMotion, covered) {
        val changed = previous != playingId
        previous = playingId
        if (changed && playingId != null && !reduceMotion && !covered && !hero.list.isScrollInProgress) {
            hero.afterglow()
        } else hero.glow.snapTo(1f)
    }
    CompactTop(glowFrom, hero, reduceMotion, minimal = true) {
        HomeSectionTitle(title, topHeading = true)
        ShortcutsRow(section, actions)
    }
}

internal val LocalShortcutLight = compositionLocalOf { Color.Unspecified }

@Composable
internal fun CompactTop(
    glowFrom: String?,
    hero: HomeHeroState? = null,
    reduceMotion: Boolean = true,
    minimal: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = Liquid.colors
    val saver by rememberPreference(DataSaverEnabledKey, false)
    val covered by LocalPageCovered.current
    val frame = rememberHeroFrame(glowFrom?.resize(160, 160), !saver && !covered)
    val tone = if (frame.tone != NeutralHeroTone) frame.tone
        else heroTone(colors.background, colors.accent)
    LaunchedEffect(hero, tone) { if (hero != null) hero.tone = tone }
    val light = homeLight(tone, colors)
    val tint = animateColorAsState(light, if (reduceMotion) snap() else tween(950), label = "compactLight")
    val intensity = if (minimal) .58f else .86f
    Box(Modifier.fillMaxWidth()) {
        Spacer(Modifier.matchParentSize().drawWithCache {
            val hue = tint.value
            val center = Offset(size.width * .18f, size.height * .20f)
            val wash = Brush.radialGradient(
                listOf(hue, hue.copy(alpha = hue.alpha * .42f), Color.Transparent),
                center, maxOf(size.height * .90f, size.width * .55f),
            )
            val echo = Brush.radialGradient(
                listOf(lerp(hue, colors.accent.copy(alpha = hue.alpha), .20f), Color.Transparent),
                Offset(size.width * .94f, size.height * .38f), size.height * .64f,
            )
            onDrawBehind {
                val t = if (reduceMotion || covered) 1f else hero?.glow?.value ?: 1f
                val wave = if (t < 1f) kotlin.math.sin(t * Math.PI).toFloat() else 0f
                drawRect(wash, alpha = intensity + .14f * wave)
                drawRect(echo, alpha = intensity * .55f + .34f * wave)
            }
        })
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(statusBarHeight() + 40.dp))
            if (minimal) {
                CompositionLocalProvider(LocalShortcutLight provides light) { content() }
            } else content()
            Spacer(Modifier.height(6.dp))
        }
    }
}
