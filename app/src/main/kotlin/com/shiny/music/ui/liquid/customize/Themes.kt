package com.shiny.music.ui.liquid.customize

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.shiny.music.ui.liquid.LiquidColors
import com.shiny.music.ui.liquid.ShinyRoseDark
import com.shiny.music.ui.liquid.accessibleOnAccent
import com.shiny.music.ui.liquid.appearance.AppearanceColor
import com.shiny.music.ui.liquid.appearance.ArtworkGlow
import com.shiny.music.ui.liquid.appearance.Atmosphere
import com.shiny.music.ui.liquid.appearance.SurfaceMaterial
import com.shiny.music.ui.liquid.liquidDarkColors

object ThemePrefs {
    val Theme = stringPreferencesKey("customizeTheme")
    val CustomAccent = intPreferencesKey("customizeThemeAccent")
    val CustomGround = stringPreferencesKey("customizeThemeGround")
    val CustomMaterial = stringPreferencesKey("customizeThemeMaterial")
    val CustomAtmosphere = stringPreferencesKey("customizeThemeAtmosphere")
}

enum class AppTheme(val title: String) {
    Shiny("Shiny"),
    Amoled("AMOLED"),
    LiquidGlass("Liquid Glass"),
    Minimal("Minimal"),
    Futuristic("Futuristic"),
    Custom("Custom"),
}

enum class ThemeGround(val title: String, val ground: Color, val lift: Color) {
    Black("Black", Color(0xFF000000), Color(0xFFEBEBF5)),
    Graphite("Graphite", Color(0xFF101012), Color(0xFFEBEBF5)),
    Midnight("Midnight", Color(0xFF080D1A), Color(0xFF9DB8FF)),
    Plum("Plum", Color(0xFF140A1A), Color(0xFFDDA8FF)),
    Forest("Forest", Color(0xFF07130E), Color(0xFF9FE8C4)),
    Espresso("Espresso", Color(0xFF15100C), Color(0xFFF0CDA8)),
}

data class ThemeLook(
    val ground: Color,
    val lift: Color,
    val raise: Float = 0.10f,
    val rim: Color = Color.White.copy(alpha = 0.13f),
    val accent: Color? = null,
    val material: SurfaceMaterial = SurfaceMaterial.Adaptive,
    val atmosphere: Atmosphere = Atmosphere.Balanced,
    val glow: ArtworkGlow = ArtworkGlow.Off,
    val amoled: Boolean = false,
)

data class CustomTheme(
    val accent: Int = AppearanceColor.ShinyTint,
    val ground: ThemeGround = ThemeGround.Midnight,
    val material: SurfaceMaterial = SurfaceMaterial.Adaptive,
    val atmosphere: Atmosphere = Atmosphere.Balanced,
)

fun AppTheme.look(custom: CustomTheme = CustomTheme()): ThemeLook? = when (this) {
    AppTheme.Shiny -> null
    AppTheme.Amoled -> ThemeLook(
        ground = Color.Black,
        lift = Color.White,
        raise = 0.045f,
        rim = Color.White.copy(alpha = 0.20f),
        material = SurfaceMaterial.Solid,
        atmosphere = Atmosphere.Off,
        amoled = true,
    )
    AppTheme.LiquidGlass -> ThemeLook(
        ground = Color(0xFF10141C),
        lift = Color(0xFFCFE0FF),
        raise = 0.13f,
        rim = Color.White.copy(alpha = 0.30f),
        material = SurfaceMaterial.Clear,
        atmosphere = Atmosphere.Immersive,
        glow = ArtworkGlow.Medium,
    )
    AppTheme.Minimal -> ThemeLook(
        ground = Color(0xFF141414),
        lift = Color.White,
        raise = 0.05f,
        rim = Color.Transparent,
        accent = Color(AppearanceColor.MonochromeDark),
        material = SurfaceMaterial.Solid,
        atmosphere = Atmosphere.Off,
    )
    AppTheme.Futuristic -> ThemeLook(
        ground = Color(0xFF070817),
        lift = Color(0xFF7F8CFF),
        raise = 0.15f,
        rim = Color(0xFF5CE1FF).copy(alpha = 0.38f),
        accent = Color(0xFF5CE1FF),
        material = SurfaceMaterial.Clear,
        atmosphere = Atmosphere.Immersive,
        glow = ArtworkGlow.Medium,
    )
    AppTheme.Custom -> ThemeLook(
        ground = custom.ground.ground,
        lift = custom.ground.lift,
        accent = if (custom.accent == AppearanceColor.ShinyTint) ShinyRoseDark else Color(custom.accent),
        material = custom.material,
        atmosphere = custom.atmosphere,
    )
}

fun ThemeLook.colors(userAccent: Color): LiquidColors {
    fun step(times: Float) = lerp(ground, lift, (raise * times).coerceAtMost(1f))
    val tint = accent ?: userAccent
    return liquidDarkColors(tint).copy(
        themed = true,
        background = ground,
        groupedBackground = ground,
        secondaryBackground = step(1f),
        secondaryGroupedBackground = step(1f),
        tertiaryBackground = step(1.7f),
        tertiaryGroupedBackground = step(1.7f),
        opaqueSeparator = step(2.2f),
        onAccent = accessibleOnAccent(tint),
        gray4 = step(2.4f),
        gray5 = step(1.7f),
        gray6 = step(1f),
        glassTint = step(1f).copy(alpha = 0.6f),
        glassRim = if (rim.alpha == 0f) Color.White.copy(alpha = 0.08f) else rim,
        sheetBackground = step(0.6f),
        panel = lift.copy(alpha = raise * 0.8f),
        panelRim = rim,
    )
}

val LocalUserColors = staticCompositionLocalOf { liquidDarkColors() }
