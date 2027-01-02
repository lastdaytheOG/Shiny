package com.shiny.music.ui.liquid.appearance

import androidx.compose.runtime.Composable
import com.shiny.music.ui.liquid.customize.CustomizeLook

// Both activities observe the system scale. Reuse it in rows and artwork instead of
// querying Settings for each composition. Changes also apply while a page stays open.
@Composable
fun rememberReducedMotion(): Boolean =
    LocalShinyAppearance.current.transitions == PageTransitions.Instant || CustomizeLook.effectiveSpeed <= 0f
