package com.shiny.music.ui.liquid.lockscreen

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.shiny.music.extensions.toEnum
import com.shiny.music.utils.PreferencesSnapshot

enum class LockLayout(val title: String, val words: Boolean = false) {
    Cover("Cover"),
    Full("Full Screen"),
    Lyrics("Lyrics", words = true),
    Vinyl("Vinyl"),
    Minimal("Minimal"),
}

enum class LockClockFace(val title: String, val roundness: Float) {
    Round("Round", 1f),
    Soft("Soft", 0.56f),
    Square("Square", 0.2f),
    Classic("Classic", 1f),
}

enum class LockClockFill(val title: String) {
    Solid("Solid"),
    Glass("Glass"),
    Outline("Outline"),
}

enum class LockClockInk(val title: String, val color: Color?) {
    White("White", Color.White),
    Cover("From the cover", null),
    Sand("Sand", Color(0xFFF3D9B1)),
    Peach("Peach", Color(0xFFFFB59A)),
    Rose("Rose", Color(0xFFFF9DB5)),
    Lilac("Lilac", Color(0xFFCDB4FF)),
    Sky("Sky", Color(0xFF9FD0FF)),
    Mint("Mint", Color(0xFFA5EBCB)),
    Lime("Lime", Color(0xFFDDF08A)),
}

enum class LockHours(val title: String) {
    System("Phone"),
    Twelve("12-hour"),
    TwentyFour("24-hour"),
}

enum class LockBackdrop(val title: String) {
    Blur("Blurred"),
    Color("Colour"),
    Photo("Photo"),
    Black("Black"),
}

object LockScreenPrefs {
    val Enabled = booleanPreferencesKey("lockScreenEnabled")
    val Refused = booleanPreferencesKey("lockScreenRefused")
    val Layout = stringPreferencesKey("lockScreenLayout")
    val ChangeWithSong = booleanPreferencesKey("lockScreenChangeWithSong")
    val Clockless = stringPreferencesKey("lockScreenClockless")
    val Face = stringPreferencesKey("lockScreenClockFace")
    val Fill = stringPreferencesKey("lockScreenClockFill")
    val Ink = stringPreferencesKey("lockScreenClockInk")
    val Weight = floatPreferencesKey("lockScreenClockWeight")
    val Stretch = floatPreferencesKey("lockScreenClockStretch")
    val Hours = stringPreferencesKey("lockScreenHours")
    val Date = booleanPreferencesKey("lockScreenDate")
    val Battery = booleanPreferencesKey("lockScreenBattery")
    val Alarm = booleanPreferencesKey("lockScreenAlarm")
    val Backdrop = stringPreferencesKey("lockScreenBackdrop")
    val Dim = floatPreferencesKey("lockScreenDim")
    val Photo = stringPreferencesKey("lockScreenPhoto")
    val Motion = booleanPreferencesKey("lockScreenMotion")
    val Words = booleanPreferencesKey("lockScreenWords")
    val Progress = booleanPreferencesKey("lockScreenProgress")
    val Like = booleanPreferencesKey("lockScreenLike")
    val UpNext = booleanPreferencesKey("lockScreenUpNext")
    val Awake = booleanPreferencesKey("lockScreenAwake")

    val WeightRange = 4f..20f
    val StretchRange = 1f..2.6f
    val DimRange = 0f..0.7f
}

@Immutable
data class LockScreenLook(
    val layout: LockLayout = LockLayout.Cover,
    val changeWithSong: Boolean = false,
    val clockless: Set<LockLayout> = emptySet(),
    val face: LockClockFace = LockClockFace.Round,
    val fill: LockClockFill = LockClockFill.Glass,
    val ink: LockClockInk = LockClockInk.White,
    val weight: Float = 12f,
    val stretch: Float = 1.35f,
    val hours: LockHours = LockHours.System,
    val date: Boolean = true,
    val battery: Boolean = false,
    val alarm: Boolean = false,
    val backdrop: LockBackdrop = LockBackdrop.Blur,
    val dim: Float = 0.2f,
    val photo: String = "",
    val motion: Boolean = true,
    val words: Boolean = true,
    val progress: Boolean = true,
    val like: Boolean = true,
    val upNext: Boolean = false,
    val awake: Boolean = false,
) {
    fun layoutFor(songId: String?): LockLayout {
        if (!changeWithSong || songId == null) return layout
        return LockLayout.entries[Math.floorMod(songId.hashCode(), LockLayout.entries.size)]
    }

    fun choose(layout: LockLayout): LockScreenLook = copy(layout = layout, changeWithSong = false)

    fun showsClock(layout: LockLayout): Boolean = layout !in clockless

    fun showClock(layout: LockLayout, on: Boolean): LockScreenLook =
        copy(clockless = if (on) clockless - layout else clockless + layout)

    fun write(to: MutablePreferences) {
        to[LockScreenPrefs.Layout] = layout.name
        to[LockScreenPrefs.ChangeWithSong] = changeWithSong
        to[LockScreenPrefs.Clockless] = namesOf(clockless)
        to[LockScreenPrefs.Face] = face.name
        to[LockScreenPrefs.Fill] = fill.name
        to[LockScreenPrefs.Ink] = ink.name
        to[LockScreenPrefs.Weight] = weight
        to[LockScreenPrefs.Stretch] = stretch
        to[LockScreenPrefs.Hours] = hours.name
        to[LockScreenPrefs.Date] = date
        to[LockScreenPrefs.Battery] = battery
        to[LockScreenPrefs.Alarm] = alarm
        to[LockScreenPrefs.Backdrop] = backdrop.name
        to[LockScreenPrefs.Dim] = dim
        to[LockScreenPrefs.Photo] = photo
        to[LockScreenPrefs.Motion] = motion
        to[LockScreenPrefs.Words] = words
        to[LockScreenPrefs.Progress] = progress
        to[LockScreenPrefs.Like] = like
        to[LockScreenPrefs.UpNext] = upNext
        to[LockScreenPrefs.Awake] = awake
    }

    companion object {
        fun namesOf(layouts: Set<LockLayout>): String = layouts.joinToString(",") { it.name }

        fun layoutsOf(names: String): Set<LockLayout> {
            val kept = names.split(',')
            return LockLayout.entries.filterTo(mutableSetOf()) { it.name in kept }
        }

        fun read(): LockScreenLook {
            val own = LockScreenLook()
            fun on(key: androidx.datastore.preferences.core.Preferences.Key<Boolean>, standard: Boolean) = PreferencesSnapshot.read(key, standard)
            return LockScreenLook(
                layout = PreferencesSnapshot.readString(LockScreenPrefs.Layout).toEnum(own.layout),
                changeWithSong = on(LockScreenPrefs.ChangeWithSong, own.changeWithSong),
                clockless = layoutsOf(PreferencesSnapshot.readString(LockScreenPrefs.Clockless).orEmpty()),
                face = PreferencesSnapshot.readString(LockScreenPrefs.Face).toEnum(own.face),
                fill = PreferencesSnapshot.readString(LockScreenPrefs.Fill).toEnum(own.fill),
                ink = PreferencesSnapshot.readString(LockScreenPrefs.Ink).toEnum(own.ink),
                weight = PreferencesSnapshot.read(LockScreenPrefs.Weight, own.weight).coerceIn(LockScreenPrefs.WeightRange),
                stretch = PreferencesSnapshot.read(LockScreenPrefs.Stretch, own.stretch).coerceIn(LockScreenPrefs.StretchRange),
                hours = PreferencesSnapshot.readString(LockScreenPrefs.Hours).toEnum(own.hours),
                date = on(LockScreenPrefs.Date, own.date),
                battery = on(LockScreenPrefs.Battery, own.battery),
                alarm = on(LockScreenPrefs.Alarm, own.alarm),
                backdrop = PreferencesSnapshot.readString(LockScreenPrefs.Backdrop).toEnum(own.backdrop),
                dim = PreferencesSnapshot.read(LockScreenPrefs.Dim, own.dim).coerceIn(LockScreenPrefs.DimRange),
                photo = PreferencesSnapshot.read(LockScreenPrefs.Photo, own.photo),
                motion = on(LockScreenPrefs.Motion, own.motion),
                words = on(LockScreenPrefs.Words, own.words),
                progress = on(LockScreenPrefs.Progress, own.progress),
                like = on(LockScreenPrefs.Like, own.like),
                upNext = on(LockScreenPrefs.UpNext, own.upNext),
                awake = on(LockScreenPrefs.Awake, own.awake),
            )
        }

        val current: State<LockScreenLook> = derivedStateOf { read() }
    }
}
