package com.shiny.music.ui.liquid.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.LaunchedEffect
import com.shiny.music.ui.liquid.appearance.rememberReducedMotion
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.shiny.music.BuildConfig
import com.shiny.music.ui.liquid.Hairline
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidTypography
@Composable
fun WhatsNewScreen(navController: NavController) {
    val latest = ShinyReleases.first()
    val earlier = ShinyReleases.drop(1)

    SettingsPage(title = "What's New", navController = navController) {
        item(key = "hero") { ReleaseHero(latest) }

        if (latest.featured.isNotEmpty()) {
            item(key = "featured") {
                SettingsSection {
                    latest.featured.forEachIndexed { index, highlight ->
                        val route = highlight.route
                        if (route == null) Note(highlight.text) else SettingsNavRow(
                            title = highlight.title,
                            subtitle = highlight.text,
                            divider = index != latest.featured.lastIndex,
                            onClick = { navController.navigate(route) { launchSingleTop = true } },
                        )
                    }
                }
            }
        }

        releaseNotes(latest, keyPrefix = "latest")

        if (earlier.isNotEmpty()) {
            item(key = "earlier") {
                SettingsSection(title = "Earlier versions") {
                    earlier.forEachIndexed { index, release ->
                        EarlierRelease(release, divider = index != earlier.lastIndex)
                    }
                }
            }
        }

        item(key = "tail") { SettingsTailSpace(40.dp) }
    }
}

@Composable
private fun ReleaseHero(release: Release) {
    val reduced = rememberReducedMotion()
    val entry = remember { androidx.compose.animation.core.Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (reduced) entry.snapTo(1f)
        else entry.animateTo(1f, androidx.compose.animation.core.tween(950))
    }
    val spectrum = remember { listOf(Color(0xFF9388FF), Color(0xFFFF83C2), Color(0xFFFFCA97)) }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = SettingsCardMargin).padding(top = 10.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF170E2E), Color(0xFF482452), Color(0xFF251534)))),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val path = Path()
            val brush = Brush.horizontalGradient(spectrum)
            val p = entry.value
            repeat(32) { index ->
                val t = index / 31f
                path.reset()
                path.moveTo(-w * 0.1f, h * (0.88f + t * 0.28f))
                path.cubicTo(w * 0.52f, h * (1.38f - t * 0.6f), w * 0.68f,
                    h * (0.86f - p * 1.12f + t * 0.78f), w * 1.1f, h * (0.38f - t * 0.45f))
                drawPath(path, brush, alpha = p * (0.7f - t * 0.44f), style = Stroke(width = 0.85.dp.toPx()))
            }
        }
        Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 52.dp)) {
            Text(if (release.version == BuildConfig.VERSION_NAME) "Current version" else "Latest version",
                style = LiquidTypography.subheadline, color = Color(0xFFFFCEE6))
            Text(release.version, style = LiquidTypography.largeTitle.copy(fontSize = 54.sp, lineHeight = 62.sp),
                color = Color.White)
        }
    }
    release.summary?.let {
        Text(it, style = LiquidTypography.title3, color = Liquid.colors.label,
            modifier = Modifier.padding(horizontal = SettingsGutter).padding(top = 18.dp))
    }
}

/** New, Improved and Fixed, each only when it has something in it. */
private fun androidx.compose.foundation.lazy.LazyListScope.releaseNotes(release: Release, keyPrefix: String) {
    listOf("New" to release.new, "Improved" to release.improved, "Fixed" to release.fixed)
        .filter { it.second.isNotEmpty() }
        .forEach { (title, notes) ->
            item(key = "$keyPrefix-$title") {
                SettingsSection(title = title) { NoteList(notes) }
            }
        }
}

@Composable
private fun NoteList(notes: List<String>) {
    Column(Modifier.padding(horizontal = SettingsGutter)) {
        notes.forEach { note -> Note(note) }
    }
}

@Composable
private fun Note(text: String) {
    val colors = Liquid.colors
    Row(Modifier.padding(vertical = 6.dp)) {
        Box(
            Modifier
                .padding(top = 9.dp)
                .size(5.dp)
                .background(colors.tertiaryLabel, CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        Text(text = text, style = LiquidTypography.callout, color = colors.label, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun EarlierRelease(release: Release, divider: Boolean) {
    val colors = Liquid.colors
    var expanded by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
        label = "releaseChevron",
    )
    Column(Modifier.fillMaxWidth()) {
        SettingsRow(
            title = "Version ${release.version}",
            subtitle = release.date,
            divider = divider && !expanded,
            trailing = {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.tertiaryLabel,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = rotation },
                )
            },
            onClick = { expanded = !expanded },
        )
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 380f)) + fadeIn(),
            exit = shrinkVertically(spring(dampingRatio = 1f, stiffness = 500f)) + fadeOut(),
        ) {
            Column(Modifier.padding(bottom = 12.dp)) {
                listOf("New" to release.new, "Improved" to release.improved, "Fixed" to release.fixed)
                    .filter { it.second.isNotEmpty() }
                    .forEach { (title, notes) ->
                        Text(
                            text = title.uppercase(),
                            style = LiquidTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                            letterSpacing = 0.8.sp,
                            color = colors.secondaryLabel,
                            modifier = Modifier.padding(start = SettingsGutter, top = 12.dp, bottom = 2.dp),
                        )
                        NoteList(notes)
                    }
                Spacer(Modifier.height(4.dp))
            }
        }
        if (divider && expanded) Hairline(startIndent = SettingsGutter)
    }
}
