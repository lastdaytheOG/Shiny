package com.shiny.music.ui.liquid

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/** Preferences that belong to the Liquid design (Settings → Appearance). */
object LiquidPrefs {
    /** The Now Playing backdrop turns slowly while music plays. */
    val PlayerMotion = booleanPreferencesKey("liquidPlayerMotion")

    /** The Now Playing artwork settles back when paused and swells when playing. */
    val ArtworkBreathe = booleanPreferencesKey("liquidArtworkBreathe")

    /** The system volume slider under the transport. */
    val ShowVolume = booleanPreferencesKey("liquidShowVolume")

    val RecapSound = booleanPreferencesKey("liquidRecapSound")

    val QueueReorderHintSeen = booleanPreferencesKey("liquidQueueReorderHintSeen")

    /** Lines fill word by word when the provider has word timings. */
    val WordByWord = booleanPreferencesKey("liquidWordByWord")
    val BestPart = booleanPreferencesKey("liquidBestPart")

    val LyricsTextSize = stringPreferencesKey("liquidLyricsTextSize")
    val LyricsTextFont = stringPreferencesKey("liquidLyricsTextFont")
    val LyricsTextInk = stringPreferencesKey("liquidLyricsTextInk")

    /**
     * The still cover drifts, ripples and catches the light while music plays. It is motion
     * Shiny makes up, not the album's own, so it is there for whoever asks for it and off
     * for everyone else: see [LivingArtworkDefault].
     */
    val LivingArtwork = booleanPreferencesKey("liquidLivingArtwork")

    /** What [LivingArtwork] is until it has been chosen: off. A cover is shown as it is. */
    const val LivingArtworkDefault = false

    /** Songs with motion artwork (Apple Music animated covers, canvases) play it in place of the cover. */
    val MotionArtwork = booleanPreferencesKey("liquidMotionArtwork")

    /** A song that only has a music video's still for artwork shows its real cover, from Apple's catalogue. */
    val AppleCovers = booleanPreferencesKey("liquidAppleCovers")

    /**
     * How the cover is presented on Now Playing — `ArtworkPresentation`. Absent means Card,
     * the square stage Shiny has always drawn, so nobody's player changes until they say so.
     */
    val ArtworkPresentation = stringPreferencesKey("appearanceArtworkPresentation")

    /** How strongly the artwork colours Now Playing — `Atmosphere`. Absent means Balanced, today's look. */
    val Atmosphere = stringPreferencesKey("appearanceAtmosphere")

    /** The light the artwork throws around itself on the stage — `ArtworkGlow`. Absent means Off. */
    val ArtworkGlow = stringPreferencesKey("appearanceArtworkGlow")

    /**
     * The finish glass is drawn with — `GlassFinish`. Only read while glass is on; "Solid"
     * is the existing Liquid Glass switch turned off, not a value of this key.
     */
    val GlassFinish = stringPreferencesKey("appearanceGlassFinish")

    /** The Now Playing look — `PlayerLook`. Absent means Shiny's own. */
    val PlayerLook = stringPreferencesKey("appearancePlayerLook")

    /** How pages replace each other — `PageTransitions`. Absent means Slide. */
    val PageTransitions = stringPreferencesKey("appearancePageTransitions")
}
