package com.shiny.music.ui.liquid.lockscreen

import android.app.Activity
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.preferences.core.edit
import com.shiny.music.R
import com.shiny.music.utils.PreferencesSnapshot
import com.shiny.music.utils.dataStore
import java.lang.ref.WeakReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber

internal object LockScreenPolicy {
    const val PausedStayMs = 10 * 60_000L

    fun wanted(enabled: Boolean, allowed: Boolean, inCall: Boolean, hasSong: Boolean, playing: Boolean, pausedForMs: Long?): Boolean =
        enabled && allowed && !inCall && hasSong && (playing || (pausedForMs != null && pausedForMs in 0..PausedStayMs))
}

object LockScreenGate {
    private const val Tag = "LockScreen"
    private const val OpenGraceMs = 5_000L
    private const val Channel = "lock_screen_player"
    private const val NoticeId = 84210
    private const val NoticeMs = 4_000L

    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pausedAt: Long? = null
    private var showing = WeakReference<Activity>(null)
    private var blockedCheck: Runnable? = null
    private var waiting = false

    fun allowed(context: Context): Boolean = Settings.canDrawOverlays(context) || canAnnounce(context)

    private fun canAnnounce(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (manager.getNotificationChannel(Channel)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || manager.canUseFullScreenIntent()
    }

    fun permissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null))

    fun appSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    val popUpSettingPhone: Boolean
        get() = Build.MANUFACTURER.lowercase() in setOf("oppo", "realme", "oneplus")

    fun onPlayingChanged(playing: Boolean) {
        pausedAt = if (playing) null else SystemClock.elapsedRealtime()
    }

    fun onScreenOff(context: Context, playing: Boolean, hasSong: Boolean, inCall: Boolean) {
        val wanted = supported && LockScreenPolicy.wanted(
            enabled = PreferencesSnapshot.read(LockScreenPrefs.Enabled, false),
            allowed = allowed(context),
            inCall = inCall,
            hasSong = hasSong,
            playing = playing,
            pausedForMs = pausedAt?.let { SystemClock.elapsedRealtime() - it },
        )
        waiting = false
        if (!wanted) {
            showing.get()?.finish()
            return
        }
        if (Settings.canDrawOverlays(context)) {
            runCatching { context.startActivity(opening(context)) }
                .onFailure { Timber.tag(Tag).w(it, "Could not open the lock screen player") }
        }
        if (showing.get() != null) return
        waiting = canAnnounce(context)
        if (!waiting) expectOpening(context.applicationContext)
    }

    fun onScreenOn(context: Context, inCall: Boolean) {
        if (!waiting) return
        waiting = false
        if (inCall || showing.get() != null) return
        if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != true) return
        announce(context.applicationContext)
        expectOpening(context.applicationContext)
    }

    fun onUnlocked(context: Context) {
        waiting = false
        settle(context)
    }

    private fun opening(context: Context): Intent = Intent(context, LockScreenActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

    private fun announce(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(Channel, "Lock screen player", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(
            context, 0, opening(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notice = NotificationCompat.Builder(context, Channel)
            .setSmallIcon(R.drawable.music_note)
            .setContentTitle("Lock screen player")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setSilent(false)
            .setTimeoutAfter(NoticeMs)
            .setFullScreenIntent(open, true)
            .build()
        runCatching { manager.notify(NoticeId, notice) }
            .onFailure { Timber.tag(Tag).w(it, "Could not announce the lock screen player") }
    }

    private fun settle(context: Context) {
        blockedCheck?.let(main::removeCallbacks)
        blockedCheck = null
        context.getSystemService(NotificationManager::class.java)?.cancel(NoticeId)
    }

    private fun expectOpening(context: Context) {
        blockedCheck?.let(main::removeCallbacks)
        blockedCheck = Runnable {
            blockedCheck = null
            if (showing.get() == null) remember(context, blocked = true)
        }.also { main.postDelayed(it, OpenGraceMs) }
    }

    internal fun opened(activity: Activity) {
        waiting = false
        settle(activity)
        showing = WeakReference(activity)
        remember(activity.applicationContext, blocked = false)
    }

    internal fun closed(activity: Activity) {
        if (showing.get() === activity) showing.clear()
    }

    private fun remember(context: Context, blocked: Boolean) {
        if (PreferencesSnapshot.read(LockScreenPrefs.Blocked, false) == blocked) return
        scope.launch { context.dataStore.edit { it[LockScreenPrefs.Blocked] = blocked } }
    }
}
