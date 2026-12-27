package com.shiny.music.ui.liquid.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shiny.music.LocalDatabase
import com.shiny.music.R
import com.shiny.music.stats.ImportedListening
import com.shiny.music.stats.LiveListens
import com.shiny.music.stats.PlayHistory
import com.shiny.music.stats.Recap
import com.shiny.music.stats.RecapPeriod
import com.shiny.music.stats.RecapSummary
import com.shiny.music.ui.liquid.Artwork
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.ui.liquid.NeutralTones
import com.shiny.music.ui.liquid.PageMargin
import com.shiny.music.ui.liquid.rememberArtworkTones
import com.shiny.music.ui.liquid.rememberRowHighlight
import com.shiny.music.ui.theme.pressScale
import com.shiny.music.ui.utils.resize
import java.time.LocalDate
import java.time.temporal.WeekFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private val CardHeight = 196.dp

private class Offered(val featured: RecapSummary?, val others: List<RecapSummary>)

@Composable
internal fun RecapEntry(onOpen: (RecapPeriod) -> Unit, modifier: Modifier = Modifier) {
    val database = LocalDatabase.current
    val context = LocalContext.current
    val voice = remember(context) { RecapVoice(context) }
    val offered by produceState<Offered?>(null, database) {
        value = withContext(Dispatchers.Default) {
            val today = LocalDate.now()
            val firstDay = WeekFields.of(context.resources.configuration.locales[0]).firstDayOfWeek
            val all = Recap.available(PlayHistory.events(database).first(), today, firstDay, LiveListens.heard(), ImportedListening.flow(database).first())
            val featured = Recap.featured(all, today)
            Offered(featured, all.filter { it !== featured }.sortedByDescending { it.period.end })
        }
    }
    val loaded = offered
    Column(modifier.fillMaxWidth()) {
        when {
            loaded == null -> Spacer(Modifier.height(CardHeight))
            loaded.featured == null -> Text(
                stringResource(R.string.recap_soon),
                style = LiquidTypography.subheadline,
                color = Liquid.colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = PageMargin),
            )
            else -> {
                RecapCard(loaded.featured, voice) { onOpen(loaded.featured.period) }
                if (loaded.others.isNotEmpty()) {
                    LazyRow(
                        Modifier.padding(top = 12.dp),
                        contentPadding = PaddingValues(horizontal = PageMargin),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(loaded.others, key = { it.period.key }) { other ->
                            val interaction = remember { MutableInteractionSource() }
                            Box(
                                Modifier.pressScale(interaction, 0.95f).clip(CircleShape).background(Liquid.colors.tertiaryFill)
                                    .clickable(interaction, rememberRowHighlight(), role = Role.Button) { onOpen(other.period) }
                                    .heightIn(min = 44.dp).padding(horizontal = 18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(voice.name(other.period), style = LiquidTypography.subheadline, color = Liquid.colors.label, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecapCard(summary: RecapSummary, voice: RecapVoice, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val tones = rememberArtworkTones(summary.covers.firstOrNull(), NeutralTones)
    BoxWithConstraints(
        Modifier.padding(horizontal = PageMargin).fillMaxWidth().height(CardHeight)
            .pressScale(interaction, 0.975f)
            .clip(RoundedCornerShape(26.dp))
            .drawBehind { drawRect(Brush.linearGradient(listOf(recapGround(tones), lerp(recapGround(tones), Color.Black, 0.3f)))) }
            .clickable(interaction, rememberRowHighlight(), role = Role.Button, onClick = onClick),
    ) {
        val roomy = maxWidth > 300.dp
        val covers = summary.covers.take(3)
        val side = if (roomy) 118.dp else 92.dp
        Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 26.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    voice.recapName(summary.period),
                    style = LiquidTypography.title1,
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    voice.minutes(summary.ms),
                    style = LiquidTypography.subheadline,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (covers.isNotEmpty()) {
                Box(Modifier.size(side, side), contentAlignment = Alignment.Center) {
                    covers.indices.reversed().forEach { i ->
                        val turn = when (i) { 0 -> 0f; 1 -> 11f; else -> -11f }
                        Artwork(
                            model = covers[i].resize(500, 500),
                            fallbackModel = covers[i],
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                rotationZ = turn
                                if (i > 0) {
                                    translationX = size.width * 0.1f * if (i == 1) 1f else -1f
                                    scaleX = 0.9f
                                    scaleY = 0.9f
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
