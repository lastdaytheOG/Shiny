package com.shiny.music.ui.liquid.player.styles

import com.shiny.music.ui.liquid.pollWhileVisible
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.shiny.music.R
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import com.shiny.music.ui.liquid.player.TransportMark
import com.shiny.music.ui.liquid.player.titleMarquee
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.media3.common.Player
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shiny.music.LocalPlayerConnection
import com.shiny.music.db.entities.LyricsEntity
import com.shiny.music.lyrics.LyricsEntry
import com.shiny.music.lyrics.LyricsUtils
import com.shiny.music.models.MediaMetadata
import com.shiny.music.ui.liquid.ArtworkTones
import com.shiny.music.ui.liquid.rememberArtworkTones
import com.shiny.music.ui.liquid.player.RequestLyricsIfMissing
import com.shiny.music.ui.liquid.player.formatTime
import com.shiny.music.ui.liquid.rememberGlassPress
import com.shiny.music.ui.liquid.glassPressScale
import com.shiny.music.ui.utils.resize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

internal val StyleInk = Color.White
internal val StyleInkSoft = Color.White.copy(alpha = 0.64f)
internal val StyleInkFaint = Color.White.copy(alpha = 0.32f)

@Immutable
internal data class StyleTones(val light: Color, val dark: Color, val vivid: Color)

@Composable
internal fun rememberStyleTones(artwork: String?): StyleTones {
    val tones = rememberArtworkTones(artwork?.resize(120, 120), ArtworkTones(Color(0xFF2C2C30), Color(0xFF55555C)))
    val stage = com.shiny.music.ui.liquid.rememberArtworkPalette(tones).tones
    return remember(stage) {
        StyleTones(
            light = lerp(stage.deep, stage.vivid, 0.55f),
            dark = lerp(stage.deep, Color.Black, 0.55f),
            vivid = stage.vivid,
        )
    }
}

internal class StyleClock(
    private val position: androidx.compose.runtime.MutableLongState,
    private val duration: androidx.compose.runtime.MutableLongState,
) {
    val positionMs: Long get() = position.longValue
    val durationMs: Long get() = duration.longValue
    val fraction: Float get() = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    fun moved(to: Long) {
        position.longValue = to
    }
}

@Composable
internal fun rememberStyleClock(expanded: Boolean, isPlaying: Boolean, metadata: MediaMetadata?, fast: Boolean): StyleClock {
    val playerConnection = LocalPlayerConnection.current
    val live = playerConnection?.service?.playerFlow?.collectAsState()?.value
    val position = remember { mutableLongStateOf(0L) }
    val duration = remember { mutableLongStateOf(0L) }
    DisposableEffect(playerConnection, live, metadata?.id) {
        val player = playerConnection?.player ?: return@DisposableEffect onDispose {}
        fun syncOnce() {
            position.longValue = player.currentPosition
            duration.longValue = player.duration.takeIf { it > 0 } ?: ((metadata?.duration ?: 0) * 1000L)
        }
        syncOnce()
        val listener = object : Player.Listener {
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                syncOnce()
            }
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                syncOnce()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(live, expanded, isPlaying, metadata?.id, fast, lifecycle) {
        val player = playerConnection?.player ?: return@LaunchedEffect
        position.longValue = player.currentPosition
        duration.longValue = player.duration.takeIf { it > 0 } ?: ((metadata?.duration ?: 0) * 1000L)
        if (!expanded || !isPlaying) return@LaunchedEffect
        val step = if (fast) 80L else 200L
        lifecycle.pollWhileVisible(step) {
            position.longValue = player.currentPosition
            duration.longValue = player.duration.takeIf { it > 0 } ?: ((metadata?.duration ?: 0) * 1000L)
        }
    }
    return remember { StyleClock(position, duration) }
}

@Composable
internal fun rememberPlayedText(clock: StyleClock): State<String> =
    remember(clock) { derivedStateOf { formatTime((clock.positionMs / 1000L) * 1000L) } }

@Composable
internal fun rememberSyncedLines(metadata: MediaMetadata?): List<LyricsEntry> {
    val playerConnection = LocalPlayerConnection.current ?: return emptyList()
    val entity by playerConnection.currentLyrics.collectAsState(initial = null)
    RequestLyricsIfMissing(metadata, entity)
    val raw = entity?.lyrics?.trim()
    val quick = remember(raw) {
        if (raw == null || raw == LyricsEntity.LYRICS_NOT_FOUND || !raw.startsWith("[")) {
            emptyList()
        } else if (raw.length <= 512) {
            LyricsUtils.parseLyrics(raw).filter { it.text.isNotBlank() }.sortedBy { it.time }
        } else {
            null
        }
    }
    val parsed by produceState(initialValue = quick ?: emptyList(), key1 = raw) {
        if (quick != null || raw == null) {
            value = quick ?: emptyList()
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            LyricsUtils.parseLyrics(raw).filter { it.text.isNotBlank() }.sortedBy { it.time }
        }
    }
    return parsed
}

@Composable
internal fun rememberLineIndex(
    lines: List<LyricsEntry>,
    clock: StyleClock,
    offsetMs: Long = 0L,
    preview: () -> Long? = { null },
): State<Int> {
    val previewed by rememberUpdatedState(preview)
    return remember(lines, clock, offsetMs) {
        derivedStateOf {
            val t = (previewed() ?: clock.positionMs) + offsetMs + 250L
            var lo = 0
            var hi = lines.lastIndex
            var found = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (lines[mid].time <= t) {
                    found = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            found
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StyleGlyphButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 26.dp,
    fill: Color = Color.White.copy(alpha = 0.12f),
    tint: Color = StyleInk,
    enabled: Boolean = true,
) {
    val preview = com.shiny.music.ui.liquid.customize.LocalPreviewOnly.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberGlassPress(interaction)
    val haptics = LocalHapticFeedback.current
    Box(
        modifier
            .size(size)
            .glassPressScale(press, 0.08f)
            .background(fill, CircleShape)
            .then(
                if (preview) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClickLabel = label,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onClick()
                        },
                    )
                }
            )
            .graphicsLayer { alpha = if (enabled || preview) 1f else 0.4f },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StylePlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    size: Dp,
    modifier: Modifier = Modifier,
    fill: Color = Color.White.copy(alpha = 0.92f),
    ink: Color = Color.Black,
) {
    val preview = com.shiny.music.ui.liquid.customize.LocalPreviewOnly.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberGlassPress(interaction)
    val haptics = LocalHapticFeedback.current
    val label = stringResource(if (isPlaying) R.string.pause else R.string.play)
    val morph = animateFloatAsState(
        targetValue = if (isPlaying) 0f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 560f),
        label = "stylePlay",
    )
    Box(
        modifier
            .size(size)
            .glassPressScale(press, 0.05f)
            .background(fill, CircleShape)
            .semantics { contentDescription = label }
            .then(
                if (preview) {
                    Modifier
                } else {
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onClick()
                        },
                    )
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        TransportMark(size * 0.5f, ink) { morph.value }
    }
}

@Immutable
internal class StyleLike(val liked: Boolean, val toggle: () -> Unit, val approve: () -> Unit)

@Composable
internal fun rememberStyleLike(): StyleLike {
    val connection = LocalPlayerConnection.current ?: return remember { StyleLike(false, {}, {}) }
    val current by connection.currentSong.collectAsState()
    val liked = current?.song?.liked == true
    return remember(connection, liked) {
        StyleLike(liked, { connection.toggleLike() }, { if (!liked) connection.toggleLike() })
    }
}

@Composable
internal fun StyleLikeButton(modifier: Modifier = Modifier, size: Dp = 44.dp, fill: Color = Color.White.copy(alpha = 0.12f)) {
    val like = rememberStyleLike()
    val pop = remember { Animatable(1f) }
    val instant = rememberReducedMotion()
    var seen by remember { mutableStateOf(like.liked) }
    LaunchedEffect(like.liked) {
        val turnedOn = like.liked && !seen
        seen = like.liked
        if (turnedOn && !instant) {
            pop.snapTo(0.72f)
            pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 520f))
        }
    }
    StyleGlyphButton(
        if (like.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        stringResource(if (like.liked) R.string.action_remove_like else R.string.action_like),
        onClick = like.toggle,
        size = size,
        iconSize = size * 0.48f,
        fill = fill,
        modifier = modifier.graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
        },
    )
}

@Composable
internal fun StyleTitleRow(song: StyleSong, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                color = StyleInk,
                fontSize = 23.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                modifier = Modifier.titleMarquee(),
            )
            Text(
                song.artist,
                color = StyleInkSoft,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        StyleLikeButton(Modifier.padding(start = 14.dp))
    }
}

@Composable
internal fun styleIsWide(): Boolean {
    if (com.shiny.music.ui.liquid.customize.LocalPreviewOnly.current) return false
    val config = LocalConfiguration.current
    return config.screenWidthDp > config.screenHeightDp
}

@Composable
internal fun Modifier.stylePage(): Modifier =
    if (com.shiny.music.ui.liquid.customize.LocalPreviewOnly.current) {
        padding(top = 18.dp, bottom = 14.dp)
    } else {
        windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
    }

@Composable
internal fun StyleTopBar(onClose: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Spacer(Modifier.size(43.dp))
    }
}

@Composable
internal fun StyleTransport(
    isPlaying: Boolean,
    canPrevious: Boolean,
    canNext: Boolean,
    actions: StyleActions,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    gap: Dp = 22.dp,
    vertical: Boolean = false,
) {
    val buttons: @Composable () -> Unit = {
        StyleGlyphButton(Icons.Rounded.SkipPrevious, "Previous", actions.previous, size = size * 0.8f, iconSize = size * 0.46f)
        StylePlayButton(isPlaying, actions.playPause, size = size)
        StyleGlyphButton(Icons.Rounded.SkipNext, "Next", actions.next, size = size * 0.8f, iconSize = size * 0.46f, enabled = canNext)
    }
    if (vertical) {
        androidx.compose.foundation.layout.Column(modifier, verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) { buttons() }
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) { buttons() }
    }
}

@Immutable
internal class StyleActions(
    val previous: () -> Unit,
    val playPause: () -> Unit,
    val next: () -> Unit,
    val seek: (Long) -> Unit,
    val close: () -> Unit,
    val more: () -> Unit,
)

@Immutable
internal class StyleSong(
    val metadata: MediaMetadata?,
    val isPlaying: Boolean,
    val canPrevious: Boolean,
    val canNext: Boolean,
    val clock: StyleClock,
    val tones: StyleTones,
    val actions: StyleActions,
) {
    val title: String get() = metadata?.title.orEmpty()
    val artist: String get() = metadata?.artists?.joinToString { it.name }.orEmpty()
    val artwork: String? get() = metadata?.thumbnailUrl
}

internal fun totalText(clock: StyleClock): String = formatTime(clock.durationMs)
