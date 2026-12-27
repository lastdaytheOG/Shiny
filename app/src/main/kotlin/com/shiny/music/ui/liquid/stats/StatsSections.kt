package com.shiny.music.ui.liquid.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiny.music.R
import com.shiny.music.stats.PeriodTopSong
import com.shiny.music.stats.PeriodTotal
import com.shiny.music.stats.StatsPeriod
import com.shiny.music.ui.liquid.InterDisplay
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.SongRow
import com.shiny.music.ui.theme.pressScale

private val HeroShape = RoundedCornerShape(32.dp)
private val ShowAllShape = RoundedCornerShape(26.dp)

@Composable
internal fun StatsAmbient(scrolled: () -> Float, modifier: Modifier = Modifier) {
    val c = Liquid.colors
    val accent = c.accent
    val dark = c.isDark
    val background = c.background
    Box(
        modifier
            .fillMaxWidth()
            .height(620.dp)
            .graphicsLayerFade(scrolled)
            .drawWithCache {
                val accentBrush = Brush.radialGradient(
                    listOf(accent.copy(alpha = if (dark) 0.42f else 0.26f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.10f),
                    radius = size.width * 1.05f,
                )
                val violetBrush = Brush.radialGradient(
                    listOf(StatsViolet.copy(alpha = if (dark) 0.30f else 0.20f), Color.Transparent),
                    center = Offset(size.width * 0.98f, size.height * 0.34f),
                    radius = size.width * 0.85f,
                )
                val fadeBrush = Brush.verticalGradient(0.55f to Color.Transparent, 1f to background)
                onDrawBehind {
                    drawRect(accentBrush)
                    drawRect(violetBrush)
                    drawRect(fadeBrush)
                }
            },
    )
}
private fun Modifier.graphicsLayerFade(scrolled: () -> Float): Modifier =
    graphicsLayer {
        val px = scrolled()
        translationY = -px * 0.35f
        alpha = (1f - px / (size.height * 0.9f)).coerceIn(0f, 1f)
    }

@Composable
internal fun StatsHeroCard(total: PeriodTotal, modifier: Modifier = Modifier, leader: PeriodTopSong? = null) {
    val c = Liquid.colors
    val minutes = rememberCountUp(total.minutes)
    val songs = rememberCountUp(total.songs.toLong())
    val artists = rememberCountUp(total.artists.toLong())
    val albums = rememberCountUp(total.albums.toLong())
    val periodLabel = stringResource(
        when (total.period) {
            StatsPeriod.Today -> R.string.stats_today
            StatsPeriod.Week -> R.string.stats_this_week
            StatsPeriod.Month -> R.string.stats_this_month
            StatsPeriod.Year -> R.string.stats_this_year
            StatsPeriod.All -> R.string.stats_all_time
        },
    )
    val milestone = when {
        total.minutes >= 1440 -> stringResource(R.string.stats_elapsed_dh, total.minutes / 1440, total.minutes / 60 % 24, total.minutes % 60)
        total.minutes >= 60 -> stringResource(R.string.stats_elapsed_hm, total.minutes / 60, total.minutes % 60)
        else -> null
    }
    val highlight = if (total.songs > 1 && total.ms > 0 && leader != null) {
        val percent = (leader.listenedMs * 100.0 / total.ms).toInt().coerceIn(0, 100)
        if (percent > 0) stringResource(R.string.stats_leading_share, leader.song.title, percent) else null
    } else null
    val description = periodLabel + ", " +
        pluralStringResource(R.plurals.stats_n_minutes, total.minutes.toInt(), total.minutes.toInt()) + ", " +
        pluralStringResource(R.plurals.stats_n_songs, total.songs, total.songs) + ", " +
        count(total.artists.toLong()) + " " + stringResource(R.string.artists) + ", " +
        count(total.albums.toLong()) + " " + stringResource(R.string.albums) + highlight?.let { ", $it" }.orEmpty()
    Column(
        modifier
            .fillMaxWidth()
            .statsGlass(HeroShape)
            .drawWithCache {
                val glow = Brush.radialGradient(
                    listOf(c.accent.copy(alpha = if (c.isDark) 0.22f else 0.12f), Color.Transparent),
                    center = Offset(0f, 0f),
                    radius = size.width * 0.9f,
                )
                onDrawBehind { drawRect(glow) }
            }
            .clearAndSetSemantics { contentDescription = description }
            .padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 22.dp),
    ) {
        Text(
            periodLabel,
            style = LiquidTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
            color = c.secondaryLabel,
        )
        androidx.compose.foundation.text.BasicText(
            text = count(minutes()),
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(22.sp, 76.sp, 2.sp),
            style = TextStyle(
                color = c.label,
                fontFamily = InterDisplay,
                fontSize = 76.sp,
                lineHeight = 84.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-2.4).sp,
                fontFeatureSettings = Tabular,
            ),
            maxLines = 1,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            listOfNotNull(stringResource(R.string.stats_minutes_listened), milestone).joinToString("  ·  "),
            style = LiquidTypography.body,
            color = c.secondaryLabel,
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatMetric(songs(), stringResource(R.string.songs), Modifier.weight(1f))
            StatMetric(artists(), stringResource(R.string.artists), Modifier.weight(1f))
            StatMetric(albums(), stringResource(R.string.albums), Modifier.weight(1f))
        }
        if (highlight != null) {
            Text(highlight, Modifier.padding(top = 16.dp), style = LiquidTypography.subheadline,
                color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StatMetric(value: Long, label: String, modifier: Modifier = Modifier) {
    val c = Liquid.colors
    Column(
        modifier.padding(top = 2.dp),
    ) {
        Text(
            count(value),
            style = LiquidTypography.title2.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Tabular),
            color = c.label,
            maxLines = 1,
        )
        Text(
            label,
            style = LiquidTypography.footnote,
            color = c.secondaryLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun TopSongsTitle(modifier: Modifier = Modifier) {
    StatsSectionTitle(stringResource(R.string.liquid_top_songs), modifier)
}

@Composable
private fun StatsSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = LiquidTypography.title2,
        color = Liquid.colors.label,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = PageMargin, end = PageMargin, top = 32.dp, bottom = 2.dp)
            .semantics { heading() },
    )
}

@Composable
internal fun ShowAllSongsButton(
    total: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Liquid.colors
    val reduced = LocalStatsReducedMotion.current
    val interaction = remember { MutableInteractionSource() }
    val turn = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.86f, stiffness = 420f),
        label = "showAllChevron",
    )
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.97f)
            .statsGlass(ShowAllShape)
            .drawWithCache {
                val glow = Brush.horizontalGradient(
                    listOf(
                        c.accent.copy(alpha = if (c.isDark) 0.24f else 0.14f),
                        c.accent.copy(alpha = if (c.isDark) 0.08f else 0.04f),
                    ),
                )
                onDrawBehind { drawRect(glow) }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = 52.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (expanded) stringResource(R.string.stats_show_less)
            else stringResource(R.string.stats_show_all_songs, count(total.toLong())),
            style = LiquidTypography.headline.copy(fontFeatureSettings = Tabular),
            color = c.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = c.accent,
            modifier = Modifier
                .padding(start = 6.dp)
                .size(24.dp)
                .graphicsLayer { rotationZ = turn.value },
        )
    }
}

@Composable
internal fun TopSongRow(
    topSong: PeriodTopSong,
    relativeTime: Float,
    rank: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    showSeparator: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalStatsReducedMotion.current
    val level = androidx.compose.animation.core.animateFloatAsState(
        targetValue = relativeTime.coerceIn(0f, 1f),
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(360),
        label = "listeningTime",
    )
    val accent = Liquid.colors.accent
    val track = Liquid.colors.label.copy(alpha = 0.12f)
    val minutes = topSong.listenedMs / 60_000
    val duration = if (topSong.listenedMs in 1 until 60_000) {
        stringResource(R.string.stats_under_one_minute)
    } else {
        pluralStringResource(
            R.plurals.stats_n_minutes,
            minutes.coerceAtLeast(0L).toInt(),
            minutes.coerceAtLeast(0L).toInt(),
        )
    }
    SongRow(
        title = topSong.song.title,
        subtitle = topSong.song.artists.joinToString { it.name },
        artwork = topSong.song.thumbnailUrl,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        explicit = topSong.song.song.explicit,
        showSeparator = showSeparator,
        artworkSize = 48.dp,
        songId = topSong.song.id,
        leadingRank = rank,
        leadingRankWidth = when {
            rank >= 1_000 -> 52.dp
            rank >= 100 -> 42.dp
            else -> 30.dp
        },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    duration,
                    style = LiquidTypography.footnote.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = Tabular),
                    color = Liquid.colors.label,
                    maxLines = 1,
                )
                Text(
                    pluralStringResource(R.plurals.liquid_plays, topSong.plays, topSong.plays),
                    style = LiquidTypography.caption2.copy(fontFeatureSettings = Tabular),
                    color = Liquid.colors.secondaryLabel,
                    maxLines = 1,
                )
                androidx.compose.foundation.Canvas(
                    Modifier.padding(top = 5.dp).size(48.dp, 2.dp),
                ) {
                    val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                    val start = Offset(if (rtl) size.width else 0f, center.y)
                    val end = Offset(if (rtl) 0f else size.width, center.y)
                    drawLine(track, start, end, size.height, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    if (level.value > 0f) drawLine(
                        accent, start, androidx.compose.ui.geometry.lerp(start, end, level.value),
                        size.height, cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
            }
        },
    )
}
