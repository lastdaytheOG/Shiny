package com.shiny.music.ui.screens

import android.annotation.SuppressLint
import androidx.datastore.preferences.core.edit
import android.graphics.Color as AndroidColor
import android.webkit.CookieManager
import com.music.innertube.utils.parseCookieString
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.music.innertube.YouTube
import com.shiny.music.R
import com.shiny.music.constants.AccountChannelHandleKey
import com.shiny.music.constants.AccountEmailKey
import com.shiny.music.constants.AccountNameKey
import com.shiny.music.constants.DataSyncIdKey
import com.shiny.music.constants.InnerTubeCookieKey
import com.shiny.music.constants.SavedAccountsKey
import com.shiny.music.constants.VisitorDataKey
import com.shiny.music.models.AccountData
import com.shiny.music.ui.liquid.ActivityIndicator
import com.shiny.music.ui.liquid.ButtonTone
import com.shiny.music.ui.liquid.GlassIconButton
import com.shiny.music.ui.liquid.Liquid
import com.shiny.music.ui.liquid.LiquidButton
import com.shiny.music.ui.liquid.LiquidTypography
import com.shiny.music.utils.dataStore
import com.shiny.music.LocalSyncUtils
import com.shiny.music.constants.YtmSyncKey
import com.shiny.music.utils.reportException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber

private val YouTubeRed = Color(0xFFFF0033)

/**
 * YouTube Music's own sign-in link. `service=youtube` and the hop through youtube.com/signin are
 * what give YouTube its session cookies: the bare `ServiceLogin?continue=music.youtube.com` signed
 * the user in to Google only and landed on YouTube Music still signed out (phone, 2026-09-30).
 */
private const val YouTubeSignInUrl =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true" +
        "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue" +
        "%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(navController: NavController) {
    val context = LocalContext.current
    val colors = Liquid.colors
    val scope = rememberCoroutineScope()

    val sync = LocalSyncUtils.current

    var webView by remember { mutableStateOf<WebView?>(null) }
    var webKey by remember { mutableIntStateOf(0) }
    var signInStarted by rememberSaveable { mutableStateOf(false) }
    var lastUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var host by remember { mutableStateOf("accounts.google.com") }
    var finishing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var hasCompletedLogin by remember { mutableStateOf(false) }
    fun finish(view: WebView, url: String, visitor: String, syncId: String) {
        if (view !== webView || hasCompletedLogin || view.url != url) return
        val cookie = CookieManager.getInstance().getCookie(url) ?: return
        if (parseCookieString(cookie)["SAPISID"].isNullOrBlank()) return
        val visitorData = visitor.ifBlank { YouTube.visitorData.orEmpty() }
        val pageDataSyncId = syncId.substringAfter("||").ifBlank { syncId.substringBefore("||") }
        hasCompletedLogin = true
        finishing = true
        failed = false
        scope.launch {
            val previousCookie = YouTube.cookie
            val previousDataSyncId = YouTube.dataSyncId
            val previousVisitor = YouTube.visitorData
            var committed = false
            try {
                YouTube.cookie = cookie
                YouTube.dataSyncId = pageDataSyncId
                YouTube.visitorData = visitorData
                val info = YouTube.accountInfo().getOrThrow()
                val account = AccountData(
                    name = info.name,
                    email = info.email.orEmpty(),
                    channelHandle = info.channelHandle.orEmpty(),
                    cookie = cookie,
                    visitorData = visitorData,
                    dataSyncId = pageDataSyncId,
                    avatarUrl = info.thumbnailUrl.orEmpty(),
                )
                val saved = context.dataStore.edit { prefs ->
                    val accounts = Json.decodeFromString<List<AccountData>>(prefs[SavedAccountsKey] ?: "[]")
                    prefs[SavedAccountsKey] = Json.encodeToString(accounts.filterNot {
                        it.cookie == cookie || when {
                            account.channelHandle.isNotBlank() -> it.channelHandle == account.channelHandle
                            account.email.isNotBlank() -> it.email == account.email
                            else -> false
                        }
                    } + account)
                    prefs[VisitorDataKey] = visitorData
                    prefs[DataSyncIdKey] = pageDataSyncId
                    prefs[AccountNameKey] = account.name
                    prefs[AccountEmailKey] = account.email
                    prefs[AccountChannelHandleKey] = account.channelHandle
                    prefs[InnerTubeCookieKey] = cookie
                }
                committed = true
                if (saved[YtmSyncKey] != false) sync.performFullSync()
                navController.navigateUp()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "YouTube sign-in failed")
                reportException(e)
                hasCompletedLogin = false
                finishing = false
                failed = true
            } finally {
                if (!committed && YouTube.cookie == cookie) {
                    YouTube.cookie = previousCookie
                    YouTube.dataSyncId = previousDataSyncId
                    YouTube.visitorData = previousVisitor
                }
            }
        }
    }

    BackHandler(enabled = finishing) {}
    BackHandler(enabled = webView?.canGoBack() == true && !finishing) { webView?.goBack() }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(
                    icon = Icons.Rounded.ChevronLeft,
                    iconSize = 28.dp,
                    onClick = { if (!finishing) navController.navigateUp() },
                    contentDescription = stringResource(R.string.close),
                )
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(18.dp).clip(CircleShape).background(YouTubeRed),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(R.drawable.play), null, tint = Color.White, modifier = Modifier.size(11.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.login_youtube_title), style = LiquidTypography.headline, color = colors.label)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 1.dp)) {
                        Icon(Icons.Rounded.Lock, null, tint = colors.secondaryLabel, modifier = Modifier.size(11.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(host, style = LiquidTypography.caption1, color = colors.secondaryLabel, maxLines = 1)
                    }
                }
                GlassIconButton(
                    icon = Icons.Rounded.Refresh,
                    onClick = { webView?.reload() },
                    contentDescription = stringResource(R.string.refresh),
                )
            }
            Box(Modifier.fillMaxWidth().height(2.dp)) {
                if (progress in 1..99) {
                    Box(Modifier.fillMaxWidth(progress / 100f).height(2.dp).background(colors.accent))
                }
            }
            Text(
                text = stringResource(R.string.login_youtube_intro),
                style = LiquidTypography.footnote,
                color = colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            key(webKey) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                    factory = { webContext ->
                        WebView(webContext).apply {
                            setBackgroundColor(if (colors.isDark) AndroidColor.BLACK else AndroidColor.WHITE)
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                    url?.let { runCatching { android.net.Uri.parse(it).host }.getOrNull()?.let { h -> host = h } }
                                    if (url != null && url.startsWith("https://")) lastUrl = url
                                }

                                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail?): Boolean {
                                    if (webView === view) webView = null
                                    (view.parent as? android.view.ViewGroup)?.removeView(view)
                                    view.destroy()
                                    webKey++
                                    return true
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    CookieManager.getInstance().flush()
                                    if (url == null || hasCompletedLogin) return
                                    val uri = android.net.Uri.parse(url)
                                    if (uri.scheme != "https") return
                                    val pageHost = uri.host.orEmpty()
                                    if (pageHost == "music.youtube.com") {
                                        view.evaluateJavascript(
                                            "[window.yt?.config_?.VISITOR_DATA || window.ytcfg?.get?.('VISITOR_DATA') || '', window.yt?.config_?.DATASYNC_ID || window.ytcfg?.get?.('DATASYNC_ID') || '']"
                                        ) { result ->
                                            val values = runCatching { Json.decodeFromString<List<String>>(result) }.getOrNull()
                                            finish(view, url, values?.getOrNull(0).orEmpty(), values?.getOrNull(1).orEmpty())
                                        }
                                    } else if (
                                        (pageHost == "youtube.com" || pageHost.endsWith(".youtube.com")) &&
                                        CookieManager.getInstance().getCookie(url)?.contains("SAPISID=") == true
                                    ) {
                                        // YouTube's sign-in hop sends a phone browser to m.youtube.com and
                                        // forgets YouTube Music (phone, 2026-09-30). The session is already
                                        // set for all of youtube.com, so carry on to YouTube Music.
                                        view.loadUrl("https://music.youtube.com/")
                                    }
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                            }
                            webView = this
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            if (signInStarted) {
                                loadUrl(lastUrl ?: YouTubeSignInUrl)
                            } else {
                                signInStarted = true
                                // Clearing is asynchronous: start the sign-in only once it is done, or it
                                // can wipe the cookies Google sets on its first page.
                                CookieManager.getInstance().removeAllCookies {
                                    CookieManager.getInstance().flush()
                                    loadUrl(YouTubeSignInUrl)
                                }
                            }
                        }
                    },
                )
            }
        }

        AnimatedVisibility(visible = finishing || failed, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.background.copy(alpha = 0.94f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.padding(horizontal = 40.dp).navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (finishing) {
                        ActivityIndicator(size = 34.dp)
                        Spacer(Modifier.height(18.dp))
                        Text(stringResource(R.string.login_finishing), style = LiquidTypography.title3, color = colors.label)
                    } else {
                        Text(
                            stringResource(R.string.login_youtube_failed),
                            style = LiquidTypography.body,
                            color = colors.label,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(18.dp))
                        LiquidButton(
                            text = stringResource(R.string.login_retry),
                            tone = ButtonTone.Filled,
                            onClick = {
                                failed = false
                                webView?.loadUrl(YouTubeSignInUrl)
                            },
                        )
                    }
                }
            }
        }
    }
}
