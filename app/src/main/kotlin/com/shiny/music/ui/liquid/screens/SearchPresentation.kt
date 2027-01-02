package com.shiny.music.ui.liquid.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shiny.music.LocalDatabase
import com.shiny.music.R
import com.shiny.music.search.SearchKind
import com.shiny.music.search.SearchShelf
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.artworkMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal fun SearchKind.widePreview() = this == SearchKind.Video || this == SearchKind.MusicVideo
internal fun SearchShelf.artworkShelf() = this == SearchShelf.Albums || this == SearchShelf.Playlists

private val timing = Regex("""[\[<]\d{1,3}:\d{2}(?:[.:]\d+)?[\]>]""")

// Only literal, single-line matches. Keep the match visible even on long synced lines.
internal fun lyricExcerpt(text: String, query: String): String? {
    val term = query.trim()
    if (term.isEmpty()) return null
    for (raw in text.lineSequence()) {
        if (!raw.contains(term, ignoreCase = true)) continue
        val line = timing.replace(raw, "").trim()
        val index = line.indexOf(term, ignoreCase = true)
        if (index < 0) continue
        val start = (index - 18).coerceAtLeast(0)
        val end = (start + 78).coerceAtMost(line.length)
        return (if (start > 0) "…" else "") + line.substring(start, end) + if (end < line.length) "…" else ""
    }
    return null
}

@Composable
internal fun cachedLyricExcerpt(id: String, query: String): String? {
    val database = LocalDatabase.current
    return key(id, query) {
        produceState<String?>(null, id, query) {
            value = withContext(Dispatchers.Default) {
                database.lyrics(id).first()?.lyrics?.let { lyricExcerpt(it, query) }
            }
        }.value
    }
}

internal fun highlightedMatch(text: String, query: String, ink: Color): AnnotatedString =
    buildAnnotatedString {
        append(text)
        if (query.isBlank()) return@buildAnnotatedString
        var i = text.indexOf(query, ignoreCase = true)
        while (i >= 0) {
            addStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = ink), i, i + query.length)
            i = text.indexOf(query, i + query.length, ignoreCase = true)
        }
    }

@Composable
internal fun SearchEmpty() {
    val colors = Liquid.colors
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(86.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(72.dp).background(colors.accent.copy(alpha = .09f), CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Search, null, tint = colors.label, modifier = Modifier.size(38.dp))
            }
            Box(Modifier.align(Alignment.BottomEnd).size(30.dp).background(colors.accent, CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, tint = colors.onAccent, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.liquid_no_results), style = LiquidTypography.title3, color = colors.label)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.liquid_no_results_body), style = LiquidTypography.subheadline,
            textAlign = TextAlign.Center, color = colors.secondaryLabel)
    }
}

@Composable
internal fun SearchSkeleton(featured: Boolean = false) {
    val fill = Liquid.colors.tertiaryFill
    val label = stringResource(R.string.loading)
    val pulse = if (artworkMotion()) rememberInfiniteTransition(label = "searchLoading").animateFloat(
        initialValue = .55f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "searchPulse",
    ) else null
    Column(Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 14.dp)
        .semantics { contentDescription = label }
        .graphicsLayer {
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
            alpha = pulse?.value ?: 1f
        }, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (featured) Spacer(Modifier.fillMaxWidth().height(174.dp).background(fill, RoundedCornerShape(24.dp)))
        repeat(3) { index ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(54.dp).background(fill, if (index == 1) CircleShape else RoundedCornerShape(12.dp)))
                Spacer(Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.fillMaxWidth(.68f - .09f * index).height(14.dp).background(fill, CircleShape))
                    Spacer(Modifier.fillMaxWidth(.42f).height(10.dp).background(fill, CircleShape))
                }
            }
        }
    }
}
