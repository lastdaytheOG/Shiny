package com.shiny.music.ui.liquid.player

// Separate the two text-heavy surfaces, including when a gesture reverses mid-flight.
internal fun paneOpacity(progress: Float) = ((progress - .46f) / .54f).coerceIn(0f, 1f)
internal fun transportOpacity(progress: Float) = (1f - progress / .46f).coerceIn(0f, 1f)
