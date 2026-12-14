

package com.shiny.music.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


object PlayerColorExtractor {

    suspend fun extractGradientColors(
        palette: Palette,
        fallbackColor: Int,
    ): List<Color> = withContext(Dispatchers.Default) {
        val swatches = palette.swatches.map { it.rgb to it.population }
        val tones = AppearanceColor.stageTonesOf(swatches, fallbackColor)
        listOf(
            Color(tones.primaryOrb),
            Color(tones.secondaryOrb),
            Color(tones.deepBase),
        )
    }
}
