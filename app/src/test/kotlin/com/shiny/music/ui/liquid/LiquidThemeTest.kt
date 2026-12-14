package com.shiny.music.ui.liquid

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidThemeTest {

    @Test
    fun onAccentMeetsWcagAaAcrossAllBuiltInAndCustomAccents() {
        val accents = listOf(
            ShinyRoseLight,
            ShinyRoseDark,
            Color(0xFF30D158), // Green
            Color(0xFFFFD60A), // Yellow
            Color(0xFF64D2FF), // Cyan
            Color(0xFFF2F2F7), // Monochrome dark mode tint
            Color(0xFF1C1C1E), // Monochrome light mode tint
            Color(0xFF5E5CE6), // Indigo
            Color(0xFFBF0032), // Deep crimson
        )
        accents.forEach { accent ->
            val darkColors = liquidDarkColors(accent)
            val lightColors = liquidLightColors(accent)
            val darkRatio = AppearanceColor.contrast(darkColors.onAccent.toArgb(), accent.toArgb())
            val lightRatio = AppearanceColor.contrast(lightColors.onAccent.toArgb(), accent.toArgb())
            assertTrue("Dark onAccent contrast too low ($darkRatio) for $accent", darkRatio >= 4.5)
            assertTrue("Light onAccent contrast too low ($lightRatio) for $accent", lightRatio >= 4.5)
        }
    }
}
