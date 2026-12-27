package com.shiny.music.shinymusic.updater

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri

/**
 * What an update notification opens. The notification's PendingIntent names this activity, and
 * the browser or the update page is only chosen here, by the app itself: a PendingIntent
 * that carried the open-ended VIEW intent would let whoever receives it decide where it goes.
 */
class UpdateActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL)
        val openUpdate = intent.getBooleanExtra(EXTRA_OPEN_UPDATE, false)
        val target = when {
            openUpdate -> Intent(this, com.shiny.music.MainActivity::class.java).apply {
                action = com.shiny.music.MainActivity.ACTION_OPEN_UPDATE
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            url != null -> Intent(Intent.ACTION_VIEW, url.toUri())
            else -> null
        }
        target?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { target?.let(::startActivity) }
        finish()
    }

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_OPEN_UPDATE = "open_update"

        fun openUrl(context: Context, url: String): Intent =
            Intent(context, UpdateActionActivity::class.java).putExtra(EXTRA_URL, url)

        fun openUpdate(context: Context): Intent =
            Intent(context, UpdateActionActivity::class.java).putExtra(EXTRA_OPEN_UPDATE, true)
    }
}
