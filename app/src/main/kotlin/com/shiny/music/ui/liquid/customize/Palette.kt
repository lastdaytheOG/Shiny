package com.shiny.music.ui.liquid.customize

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.shiny.music.ui.liquid.LiquidColors

internal fun LiquidColors.harmonized(lift: Color): LiquidColors {
    val ink = lerp(Color.White, lift, .18f)
    val control = lerp(Color.White, lift, .52f)
    val neutral = lerp(Color.White, lift, .32f)
    return copy(
        label = ink,
        secondaryLabel = neutral.copy(alpha = if (scene == null) .74f else .83f),
        tertiaryLabel = neutral.copy(alpha = .58f),
        quaternaryLabel = neutral.copy(alpha = .35f),
        fill = control.copy(alpha = .20f), secondaryFill = control.copy(alpha = .155f),
        tertiaryFill = control.copy(alpha = .115f), quaternaryFill = control.copy(alpha = .075f),
        gray = lerp(background, neutral, .64f), gray2 = lerp(background, neutral, .43f),
        gray3 = lerp(background, neutral, .30f),
        separator = control.copy(alpha = .17f), panelSeparator = control.copy(alpha = .105f),
        selection = lerp(control, accent, if (airy) 0f else .32f).copy(alpha = .19f),
    )
}
