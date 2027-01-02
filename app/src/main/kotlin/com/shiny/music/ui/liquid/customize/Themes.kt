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
    val CustomGroundColor = intPreferencesKey("customizeThemeGroundColor")
    val CustomBackdrop = stringPreferencesKey("customizeThemeBackdrop")
    val CustomCorners = stringPreferencesKey("customizeThemeCorners")
    val Saved = stringPreferencesKey("customizeThemeSaved")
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
    Graphite("Graphite", Color(0xFF1B1B1E), Color(0xFFEBEBF5)),
    Midnight("Midnight", Color(0xFF0E1830), Color(0xFF9DB8FF)),
    Plum("Plum", Color(0xFF241030), Color(0xFFDDA8FF)),
    Forest("Forest", Color(0xFF0B251A), Color(0xFF9FE8C4)),
    Espresso("Espresso", Color(0xFF281B11), Color(0xFFF0CDA8)),
}

data class ThemeLook(
    val theme: AppTheme,
    val ground: Color,
    val lift: Color,
    val raise: Float = 0.10f,
    val rim: Color = Color.White.copy(alpha = 0.13f),
    val accent: Color? = null,
    val material: SurfaceMaterial = SurfaceMaterial.Adaptive,
    val atmosphere: Atmosphere = Atmosphere.Balanced,
    val glow: ArtworkGlow = ArtworkGlow.Off,
    val amoled: Boolean = false,
    val scene: ThemeScene? = null,
    val cell: Color? = null,
    val corners: Float = 1f,
    val airy: Boolean = false,
)

enum class ThemeCorners(val title: String, val scale: Float) {
    Square("Square", 0.3f),
    Soft("Soft", 1f),
    Round("Round", 1.7f),
}

data class CustomTheme(
    val accent: Int = AppearanceColor.ShinyTint,
    val ground: ThemeGround = ThemeGround.Midnight,
    val material: SurfaceMaterial = SurfaceMaterial.Adaptive,
    val atmosphere: Atmosphere = Atmosphere.Balanced,
    val groundColor: Int = 0,
    val backdrop: ThemeBackdrop = ThemeBackdrop.Plain,
    val corners: ThemeCorners = ThemeCorners.Soft,
) {
    val tint: Color get() = if (accent == AppearanceColor.ShinyTint) ShinyRoseDark else Color(accent)
    val page: Color get() = if (groundColor == 0) ground.ground else Color(groundColor)
    val lift: Color get() = if (groundColor == 0) ground.lift else lerp(Color(groundColor).atFullLight(), Color.White, 0.55f)

    fun encode(): String = listOf(accent, ground.name, material.name, atmosphere.name, groundColor, backdrop.name, corners.name).joinToString("|")

    companion object {
        const val SavedMax = 8

        fun decode(text: String): CustomTheme? {
            val parts = text.split("|")
            if (parts.size != 7) return null
            return runCatching {
                CustomTheme(
                    parts[0].toInt(), ThemeGround.valueOf(parts[1]), SurfaceMaterial.valueOf(parts[2]), Atmosphere.valueOf(parts[3]),
                    parts[4].toInt(), ThemeBackdrop.valueOf(parts[5]), ThemeCorners.valueOf(parts[6]),
                )
            }.getOrNull()
        }

        fun decodeAll(text: String?): List<CustomTheme> = text.orEmpty().split("\n").mapNotNull(::decode).distinct().take(SavedMax)
    }
}

private fun Color.atFullLight(): Color {
    val top = maxOf(red, green, blue).coerceAtLeast(0.01f)
    return Color(red / top, green / top, blue / top)
}

fun accentOfHue(hue: Float): Color = Color.hsv(hue.coerceIn(0f, 359.9f), 0.62f, 1f)

fun groundOfHue(hue: Float): Color = Color.hsv(hue.coerceIn(0f, 359.9f), 0.68f, 0.17f)

fun hueOf(color: Color): Float {
    val high = maxOf(color.red, color.green, color.blue)
    val span = high - minOf(color.red, color.green, color.blue)
    if (span < 0.001f) return 0f
    val sector = when (high) {
        color.red -> ((color.green - color.blue) / span).mod(6f)
        color.green -> (color.blue - color.red) / span + 2f
        else -> (color.red - color.green) / span + 4f
    }
    return sector * 60f
}

fun AppTheme.look(custom: CustomTheme = CustomTheme()): ThemeLook? = when (this) {
    AppTheme.Shiny -> null
    AppTheme.Amoled -> ThemeLook(
        theme = this,
        ground = Color.Black,
        lift = Color(0xFFE4E6F1),
        raise = 0.082f,
        rim = Color(0x33D9DCE9),
        material = SurfaceMaterial.Solid,
        atmosphere = Atmosphere.Off,
        amoled = true,
        cell = Color.Black,
    )
    AppTheme.LiquidGlass -> ThemeLook(
        theme = this,
        ground = Color(0xFF0A1020),
        lift = Color(0xFFCFE0FF),
        raise = 0.11f,
        rim = Color.White.copy(alpha = 0.34f),
        material = SurfaceMaterial.Clear,
        atmosphere = Atmosphere.Immersive,
        glow = ArtworkGlow.Medium,
        scene = ThemeScene(ThemeBackdrop.Glow, Color(0xFF3D7BFF), Color(0xFF9A5BFF), Color(0xFF17B8C4)),
        cell = Color.White.copy(alpha = 0.10f),
        corners = 1.35f,
    )
    AppTheme.Minimal -> ThemeLook(
        theme = this,
        ground = Color(0xFF161513),
        lift = Color(0xFFFFF0DA),
        raise = 0.085f,
        rim = Color.Transparent,
        accent = Color(0xFFFFF6E9),
        material = SurfaceMaterial.Solid,
        atmosphere = Atmosphere.Off,
        cell = Color.Transparent,
        corners = 0.4f,
        airy = true,
    )
    AppTheme.Futuristic -> ThemeLook(
        theme = this,
        ground = Color(0xFF060B19),
        lift = Color(0xFF849FFF),
        raise = 0.13f,
        rim = Color(0xFF69E4F6).copy(alpha = 0.30f),
        accent = Color(0xFF69E4F6),
        material = SurfaceMaterial.Clear,
        atmosphere = Atmosphere.Immersive,
        glow = ArtworkGlow.Medium,
        scene = ThemeScene(ThemeBackdrop.Horizon, Color(0xFF69E4F6), Color(0xFF8065F5), Color(0xFF4384EB)),
        cell = Color(0xFF101D38).copy(alpha = 0.72f),
        corners = 0.55f,
    )
    AppTheme.Custom -> {
        val scene = if (custom.backdrop == ThemeBackdrop.Plain) null else {
            val page = custom.page
            val plain = maxOf(page.red, page.green, page.blue) - minOf(page.red, page.green, page.blue) < 0.04f
            val hue = hueOf(if (plain) custom.tint else page)
            ThemeScene(custom.backdrop, accentOfHue(hue), accentOfHue((hue + 24f) % 360f), accentOfHue((hue + 338f) % 360f))
        }
        ThemeLook(
            theme = this,
            ground = custom.page,
            lift = lerp(custom.lift, custom.tint, 0.12f),
            rim = lerp(custom.lift, custom.tint, 0.22f).copy(alpha = 0.19f),
            accent = custom.tint,
            material = custom.material,
            atmosphere = custom.atmosphere,
            scene = scene,
            cell = if (scene != null) custom.lift.copy(alpha = 0.10f) else null,
            corners = custom.corners.scale,
        )
    }
}

fun ThemeLook.colors(userAccent: Color): LiquidColors {
    fun step(times: Float): Color {
        val amount = (raise * times).coerceAtMost(1f)
        // Linear channel steps keep raised black surfaces distinct near zero.
        if (amoled) return Color(lift.red * amount, lift.green * amount, lift.blue * amount)
        return lerp(ground, lift, amount)
    }
    val tint = accent ?: userAccent
    val palette = liquidDarkColors(tint).copy(
        themed = true,
        secondaryLabel = Color(0xFFEBEBF5).copy(alpha = if (scene != null) 0.8f else 0.72f),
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
        glassTint = step(1f).copy(alpha = if (material == SurfaceMaterial.Clear) 0.92f else 0.6f),
        glassRim = if (rim.alpha == 0f) Color.White.copy(alpha = 0.08f) else rim,
        sheetBackground = step(0.6f),
        panel = lift.copy(alpha = raise * 0.8f),
        panelRim = rim,
        scene = scene,
        cell = cell ?: step(1f),
        airy = airy,
        corners = corners,
    )
    if (theme == AppTheme.LiquidGlass) return palette
    return palette.harmonized(lift)
}

val LocalUserColors = staticCompositionLocalOf { liquidDarkColors() }
