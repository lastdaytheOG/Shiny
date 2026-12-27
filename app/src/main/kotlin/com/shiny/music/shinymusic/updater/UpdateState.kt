package com.shiny.music.shinymusic.updater

import android.content.Context
import android.content.SharedPreferences
import android.os.Environment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.shiny.music.BuildConfig
import java.io.File

private const val KEY_AVAILABLE_VERSION = "available_version"

internal fun pendingUpdate(saved: String?, current: String): String? = saved?.takeIf { isNewerVersion(it, current) }

fun clearOldUpdateFiles(context: Context) {
    val folder = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return
    listOf("shiny.apk", "shiny_temp.zip").forEach { File(folder, "shiny_updates/$it").delete() }
}

fun saveAvailableUpdate(context: Context, version: String?) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
        if (version == null) remove(KEY_AVAILABLE_VERSION) else putString(KEY_AVAILABLE_VERSION, version)
    }.apply()
}

private fun SharedPreferences.pending() = pendingUpdate(getString(KEY_AVAILABLE_VERSION, null), BuildConfig.VERSION_NAME)

@Composable
fun rememberAvailableUpdate(): String? {
    val prefs = LocalContext.current.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val version by produceState(prefs.pending(), prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changed, key ->
            if (key == KEY_AVAILABLE_VERSION) value = changed.pending()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        value = prefs.pending()
        awaitDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return version
}
