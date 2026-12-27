package com.shiny.music.ui.liquid.lockscreen

import android.app.Activity
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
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

    fun alreadyUnlocked(lit: Boolean, locked: Boolean): Boolean = lit && !locked

    fun refused(showing: Boolean, announced: Boolean, locked: Boolean, lit: Boolean, quiet: Boolean): Boolean =
        !showing && (!announced || (locked && lit && !quiet))

    fun nextStep(access: LockAccess, refused: Boolean): LockStep? = when {
        access.allowed && access.brand == LockBrand.Xiaomi && access.brandSwitch == false -> LockStep.Xiaomi
        access.allowed && !refused -> null
        !access.notifications -> LockStep.Notifications
        !access.channel -> LockStep.Channel
        !access.fullScreen -> LockStep.FullScreen
        !access.overlay -> LockStep.Overlay
        access.brand == LockBrand.Oppo && access.brandSwitch != true -> LockStep.PopUps
        else -> LockStep.Phone
    }

    fun brand(manufacturer: String): LockBrand = when (manufacturer.lowercase()) {
        "oppo", "realme", "oneplus" -> LockBrand.Oppo
        "xiaomi", "redmi", "poco" -> LockBrand.Xiaomi
        else -> LockBrand.Other
    }

    fun worthAnotherTry(asked: LockStep?, next: LockStep?, access: LockAccess): Boolean = when (next) {
        LockStep.Notifications, LockStep.Channel, LockStep.FullScreen -> false
        LockStep.Overlay -> asked != null && asked != LockStep.Overlay
        LockStep.PopUps, LockStep.Xiaomi -> asked != null && (asked != next || access.brandSwitch != false)
        else -> asked != null
    }
}

enum class LockStep { Notifications, Channel, FullScreen, Overlay, PopUps, Xiaomi, Phone }

enum class LockBrand { Oppo, Xiaomi, Other }

data class LockAccess(
    val allowed: Boolean,
    val notifications: Boolean,
    val channel: Boolean,
    val fullScreen: Boolean,
    val overlay: Boolean,
    val brand: LockBrand = LockBrand.Other,
    val brandSwitch: Boolean? = null,
)

object LockScreenGate {
    private const val Tag = "LockScreen"
    private const val OpenGraceMs = 5_000L
    private const val Channel = "lock_screen_player"
    private const val NoticeId = 84210
    private const val NoticeMs = 4_000L
    private const val OppoPopUpsOp = 10003
    private const val XiaomiLockScreenOp = 10020
    private const val XiaomiPopUpsOp = 10021

    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1

    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pausedAt: Long? = null
    private var showing = WeakReference<Activity>(null)
    private var blockedCheck: Runnable? = null
    private var waiting = false
    private var light: DisplayManager.DisplayListener? = null

    fun allowed(context: Context): Boolean = Settings.canDrawOverlays(context) || canAnnounce(context)

    private fun canAnnounce(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (manager.getNotificationChannel(Channel)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        return canFillScreen(manager)
    }

    private fun canFillScreen(manager: NotificationManager): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || manager.canUseFullScreenIntent()

    fun access(context: Context): LockAccess {
        val manager = context.getSystemService(NotificationManager::class.java)
        val brand = LockScreenPolicy.brand(Build.MANUFACTURER)
        val importance = manager?.getNotificationChannel(Channel)?.importance ?: NotificationManager.IMPORTANCE_HIGH
        return LockAccess(
            allowed = allowed(context),
            notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            channel = importance >= NotificationManager.IMPORTANCE_HIGH,
            fullScreen = manager == null || canFillScreen(manager),
            overlay = Settings.canDrawOverlays(context),
            brand = brand,
            brandSwitch = when (brand) {
                LockBrand.Oppo -> switchOn(context, OppoPopUpsOp)
                LockBrand.Xiaomi -> listOfNotNull(switchOn(context, XiaomiLockScreenOp), switchOn(context, XiaomiPopUpsOp))
                    .takeIf { it.isNotEmpty() }?.all { it }
                LockBrand.Other -> null
            },
        )
    }

    private fun switchOn(context: Context, op: Int): Boolean? = runCatching {
        val number = Int::class.javaPrimitiveType
        val mode = AppOpsManager::class.java.getMethod("checkOpNoThrow", number, number, String::class.java)
            .invoke(context.getSystemService(AppOpsManager::class.java), op, Process.myUid(), context.packageName) as Int
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrNull()

    fun settingsIntent(context: Context, step: LockStep): Intent {
        val app = Uri.fromParts("package", context.packageName, null)
        return when (step) {
            LockStep.Notifications -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            LockStep.Channel -> Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, Channel)
            LockStep.FullScreen ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, app)
                else appSettingsIntent(context)
            LockStep.Overlay -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)
            LockStep.PopUps -> Intent(Settings.ACTION_SETTINGS)
            LockStep.Xiaomi -> Intent("miui.intent.action.APP_PERM_EDITOR")
                .setPackage("com.miui.securitycenter")
                .putExtra("extra_pkgname", context.packageName)
            LockStep.Phone -> appSettingsIntent(context)
        }
    }

    fun appSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    fun onPlayingChanged(playing: Boolean) {
        pausedAt = if (playing) null else SystemClock.elapsedRealtime()
    }

    fun onScreenOff(context: Context, playing: Boolean, hasSong: Boolean, inCall: Boolean, artwork: String?) {
        val wanted = supported && LockScreenPolicy.wanted(
            enabled = PreferencesSnapshot.read(LockScreenPrefs.Enabled, false),
            allowed = allowed(context),
            inCall = inCall,
            hasSong = hasSong,
            playing = playing,
            pausedForMs = pausedAt?.let { SystemClock.elapsedRealtime() - it },
        )
        waiting = false
        settle(context)
        val alreadyUnlocked = LockScreenPolicy.alreadyUnlocked(
            lit = context.getSystemService(PowerManager::class.java)?.isInteractive == true,
            locked = context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true,
        )
        if (!wanted || alreadyUnlocked) {
            showing.get()?.finish()
            return
        }
        scope.launch { LockWarmth.prepare(context.applicationContext, artwork) }
        if (Settings.canDrawOverlays(context)) {
            runCatching { context.startActivity(opening(context)) }
                .onFailure { Timber.tag(Tag).w(it, "Could not open the lock screen player") }
        }
        if (showing.get() != null) return
        waiting = canAnnounce(context)
        if (waiting) watchForLight(context.applicationContext, inCall) else expectOpening(context.applicationContext, announced = false)
    }

    private fun watchForLight(context: Context, inCall: Boolean) {
        stopWatching(context)
        val displays = context.getSystemService(DisplayManager::class.java) ?: return
        val watch = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) = Unit
            override fun onDisplayRemoved(id: Int) = Unit
            override fun onDisplayChanged(id: Int) {
                if (id != Display.DEFAULT_DISPLAY || displays.getDisplay(id)?.state != Display.STATE_ON) return
                if (context.getSystemService(PowerManager::class.java)?.isInteractive != true) return
                onScreenOn(context, inCall)
            }
        }
        light = watch
        displays.registerDisplayListener(watch, main)
    }

    private fun stopWatching(context: Context) {
        light?.let { context.getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(it) }
        light = null
    }

    fun onScreenOn(context: Context, inCall: Boolean) {
        stopWatching(context.applicationContext)
        if (!waiting) return
        waiting = false
        if (inCall || showing.get() != null) return
        if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != true) return
        announce(context.applicationContext)
        expectOpening(context.applicationContext, announced = true)
    }

    fun onUnlocked(context: Context) {
        stopWatching(context.applicationContext)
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

    private fun expectOpening(context: Context, announced: Boolean) {
        blockedCheck?.let(main::removeCallbacks)
        blockedCheck = Runnable {
            blockedCheck = null
            val refused = LockScreenPolicy.refused(
                showing = showing.get() != null,
                announced = announced,
                locked = context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true,
                lit = context.getSystemService(PowerManager::class.java)?.isInteractive == true,
                quiet = (context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter ?: 0) >
                    NotificationManager.INTERRUPTION_FILTER_ALL,
            )
            if (refused) remember(context, refused = true)
        }.also { main.postDelayed(it, OpenGraceMs) }
    }

    internal fun opened(activity: Activity) {
        waiting = false
        settle(activity)
        showing = WeakReference(activity)
        remember(activity.applicationContext, refused = false)
    }

    internal fun closed(activity: Activity) {
        if (showing.get() === activity) showing.clear()
    }

    private fun remember(context: Context, refused: Boolean) {
        if (PreferencesSnapshot.read(LockScreenPrefs.Refused, false) == refused) return
        scope.launch { context.dataStore.edit { it[LockScreenPrefs.Refused] = refused } }
    }
}
