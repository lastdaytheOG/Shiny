package com.shiny.music.playback

object MediaCallers {
    const val Unnamed = "android.media.session.MediaController"

    @JvmStatic
    fun named(packageName: String?): String = if (packageName.isNullOrEmpty()) Unnamed else packageName
}
