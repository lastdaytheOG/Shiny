package com.shiny.music.ui.liquid.customize

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.shiny.music.R
import com.shiny.music.constants.SwipeToSongKey
import com.shiny.music.ui.liquid.appearance.SurfaceMaterial
import com.shiny.music.utils.PreferencesSnapshot
import com.shiny.music.extensions.toEnum

internal val LocalPreviewOnly = compositionLocalOf { false }

object CustomizePrefs {
    val CoverRounding = floatPreferencesKey("customizeCoverRounding")
    val Animations = booleanPreferencesKey("customizeAnimations")
    val AnimationSpeed = floatPreferencesKey("customizeAnimationSpeed")
    val SwipeRight = stringPreferencesKey("customizeSwipeRight")
    val SwipeLeft = stringPreferencesKey("customizeSwipeLeft")
    val SwipeDownAnywhere = booleanPreferencesKey("customizeSwipeDownAnywhere")
    val PlayerStatusBar = booleanPreferencesKey("customizePlayerStatusBar")
    val PlayerNavBar = booleanPreferencesKey("customizePlayerNavBar")
    val PlaylistStyle = stringPreferencesKey("customizePlaylistStyle")
    val HomeStyle = stringPreferencesKey("customizeHomeStyle")
    val SongListStyle = stringPreferencesKey("customizeSongListStyle")
    val LyricsStyle = stringPreferencesKey("customizeLyricsStyle")
    val ProgressiveBlur = booleanPreferencesKey("customizeProgressiveBlur")
    val BlurQuality = stringPreferencesKey("customizeBlurQuality")
    val BlurStrength = floatPreferencesKey("customizeBlurStrength")
    val ElementBlur = booleanPreferencesKey("customizeElementBlur")

    const val CoverRoundingDefault = 25f
    const val CoverRoundingMax = 45f

    const val BlurStrengthDefault = 25f
    const val BlurStrengthMin = 10f
    const val BlurStrengthMax = 50f
}

enum class PlaylistStyle(val title: String, val blurb: String) {
    Classic("Classic", "The cover centred over its own colour"),
    Flow("Flow", "The cover edge to edge, the title over its foot"),
    Minimal("Minimal", "No cover, just the title over a wash of its colour"),
}

enum class HomeStyle(val title: String, val blurb: String) {
    Hero("Showcase", "Big artwork cards to swipe through"),
    Poster("Poster", "A focused cover with details below"),
    ListenNow("Quick Play", "A short list of songs to start with"),
    HopIn("Minimal", "Your playlists as tiles, one tap from playing"),
}

enum class SongListStyle(val title: String, val blurb: String) {
    List("List", "Rows of songs with a small cover"),
    Stack("Stack", "Posters stacked like records, scroll to flip through them"),
    Spiral("Spiral", "Floating song pills in a 3D ribbon; pinch to fan and scatter"),
}

enum class LyricsStyle(val title: String, val blurb: String, val glow: Boolean, val rise: Boolean, val words: Boolean, val cascade: Boolean) {
    Shiny("Shiny", "Words light up as they're sung and glow, lines follow in a wave", glow = true, rise = false, words = true, cascade = true),
    Rise("Rise", "Words lift into place as they're sung, with the glow", glow = true, rise = true, words = true, cascade = true),
    Calm("Calm", "Words light up as they're sung, without the glow", glow = false, rise = false, words = true, cascade = true),
    Plain("Plain", "Whole lines light at once and the page moves as one", glow = false, rise = false, words = false, cascade = false),
}

data class GlassTuning(val strength: Float, val low: Boolean)

enum class BlurQuality(val title: String) {
    High("High"),
    Low("Low"),
}

val AnimationSpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

fun animationSpeedLabel(speed: Float): String {
    val text = if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().trimEnd('0')
    return "${text}x"
}

enum class SongSwipeAction(val title: String, val pill: String, @DrawableRes val icon: Int, val color: Color) {
    Library("Add or remove from library", "Library", R.drawable.library_add, Color(0xFF9B72F2)),
    Queue("Add to queue", "Add to queue", R.drawable.queue_music, Color(0xFF34C759)),
    Download("Download", "Download", R.drawable.download, Color(0xFF0A84FF)),
    PlayNext("Play next", "Play next", R.drawable.playlist_play, Color(0xFFFF9F0A)),
    AddToPlaylist("Add to playlist", "Add to playlist", R.drawable.playlist_add, Color(0xFFFF375F)),
    Details("View details", "Details", R.drawable.info, Color(0xFF5AC8FA)),
}

val DefaultSwipeRight = SongSwipeAction.PlayNext
val DefaultSwipeLeft = SongSwipeAction.Queue

object CustomizeLook {
    private var systemScale by mutableFloatStateOf(1f)

    private val animationsState = derivedStateOf { PreferencesSnapshot.read(CustomizePrefs.Animations, true) }
    private val speedState = derivedStateOf { PreferencesSnapshot.read(CustomizePrefs.AnimationSpeed, 1f) }
    private val coverScaleState = derivedStateOf {
        PreferencesSnapshot.read(CustomizePrefs.CoverRounding, CustomizePrefs.CoverRoundingDefault)
            .coerceIn(0f, CustomizePrefs.CoverRoundingMax) / CustomizePrefs.CoverRoundingDefault * (themeLookState.value?.corners ?: 1f)
    }
    private val swipeToSongState = derivedStateOf { PreferencesSnapshot.read(SwipeToSongKey, true) }
    private val swipeRightState = derivedStateOf { PreferencesSnapshot.readString(CustomizePrefs.SwipeRight).toEnum(DefaultSwipeRight) }
    private val swipeLeftState = derivedStateOf { PreferencesSnapshot.readString(CustomizePrefs.SwipeLeft).toEnum(DefaultSwipeLeft) }
    private val playlistStyleState = derivedStateOf { PreferencesSnapshot.readString(CustomizePrefs.PlaylistStyle).toEnum(PlaylistStyle.Classic) }
    private val homeStyleState = derivedStateOf { PreferencesSnapshot.readString(CustomizePrefs.HomeStyle).toEnum(HomeStyle.Hero) }
    private val songListStyleState = derivedStateOf { PreferencesSnapshot.readString(CustomizePrefs.SongListStyle).toEnum(SongListStyle.List) }
    private val lyricsStyleState = derivedStateOf { PreferencesSnapshot.readString(CustomizePrefs.LyricsStyle).toEnum(LyricsStyle.Shiny) }
    private val progressiveBlurState = derivedStateOf { PreferencesSnapshot.read(CustomizePrefs.ProgressiveBlur, true) }
    private val blurQualityState = derivedStateOf { PreferencesSnapshot.readString(CustomizePrefs.BlurQuality).toEnum(BlurQuality.High) }
    private val blurScaleState = derivedStateOf {
        PreferencesSnapshot.read(CustomizePrefs.BlurStrength, CustomizePrefs.BlurStrengthDefault)
            .coerceIn(CustomizePrefs.BlurStrengthMin, CustomizePrefs.BlurStrengthMax) / CustomizePrefs.BlurStrengthDefault
    }
    private val elementBlurState = derivedStateOf { PreferencesSnapshot.read(CustomizePrefs.ElementBlur, true) }

    private val themeState = derivedStateOf { PreferencesSnapshot.readString(ThemePrefs.Theme).toEnum(AppTheme.Shiny) }
    private val customThemeState = derivedStateOf {
        val standard = CustomTheme()
        CustomTheme(
            accent = PreferencesSnapshot.read(ThemePrefs.CustomAccent, standard.accent),
            ground = PreferencesSnapshot.readString(ThemePrefs.CustomGround).toEnum(standard.ground),
            material = PreferencesSnapshot.readString(ThemePrefs.CustomMaterial).toEnum(standard.material),
            atmosphere = PreferencesSnapshot.readString(ThemePrefs.CustomAtmosphere).toEnum(standard.atmosphere),
            groundColor = PreferencesSnapshot.read(ThemePrefs.CustomGroundColor, 0),
            backdrop = PreferencesSnapshot.readString(ThemePrefs.CustomBackdrop).toEnum(standard.backdrop),
            corners = PreferencesSnapshot.readString(ThemePrefs.CustomCorners).toEnum(standard.corners),
        )
    }
    private val themeLookState = derivedStateOf { themeState.value.look(customThemeState.value) }

    val theme: AppTheme get() = themeState.value
    val customTheme: CustomTheme get() = customThemeState.value
    val themeLook: ThemeLook? get() = themeLookState.value
    val themeIsSolid: Boolean get() = themeLook?.material == SurfaceMaterial.Solid

    val animations: Boolean get() = animationsState.value
    val speed: Float get() = speedState.value

    val coverScale: Float
        get() = coverScaleState.value

    val swipeToSong: Boolean get() = swipeToSongState.value
    val swipeRight: SongSwipeAction get() = swipeRightState.value
    val swipeLeft: SongSwipeAction get() = swipeLeftState.value

    val playlistStyle: PlaylistStyle get() = playlistStyleState.value
    val homeStyle: HomeStyle get() = homeStyleState.value
    val songListStyle: SongListStyle get() = songListStyleState.value
    val lyricsStyle: LyricsStyle get() = lyricsStyleState.value

    val progressiveBlur: Boolean get() = progressiveBlurState.value
    val blurQuality: BlurQuality get() = blurQualityState.value

    val blurScale: Float
        get() = blurScaleState.value

    val glassTuning: State<GlassTuning> = derivedStateOf {
        GlassTuning(blurScale, blurQuality == BlurQuality.Low)
    }

    val elementBlur: Boolean get() = elementBlurState.value

    val durationScale: MotionDurationScale = object : MotionDurationScale {
        override val scaleFactor: Float
            get() = if (!animations) 0f else systemScale / speed.coerceAtLeast(0.1f)
    }

    val effectiveSpeed: Float
        get() = if (!animations || systemScale <= 0f) 0f else speed.coerceAtLeast(0.1f) / systemScale

    private var observer: ContentObserver? = null

    fun followSystemScale(context: Context) {
        val resolver = context.applicationContext.contentResolver
        fun read() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        systemScale = read()
        if (observer != null) return
        observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemScale = read()
            }
        }.also {
            resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, it)
        }
    }
}

fun Shape.withCoverRounding(): Shape {
    if (this !is CornerBasedShape) return this
    val scale = CustomizeLook.coverScale
    if (scale == 1f) return this
    return ScaledCorners(this, scale)
}

private class ScaledCorners(private val base: CornerBasedShape, private val scale: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val limit = size.minDimension / 2f
        fun scaled(corner: CornerSize) = CornerSize((corner.toPx(size, density) * scale).coerceIn(0f, limit))
        return RoundedCornerShape(
            topStart = scaled(base.topStart),
            topEnd = scaled(base.topEnd),
            bottomEnd = scaled(base.bottomEnd),
            bottomStart = scaled(base.bottomStart),
        ).createOutline(size, layoutDirection, density)
    }

    override fun equals(other: Any?): Boolean = other is ScaledCorners && other.base == base && other.scale == scale
    override fun hashCode(): Int = base.hashCode() * 31 + scale.hashCode()
}
