package com.twilighty.lmusic.presentation.ytmusic.auth

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicAccountInfo
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicAuth
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicRepository
import com.twilighty.lmusic.data.ytmusic.YouTubeMusicSession
import com.twilighty.lmusic.ui.theme.GoogleSansRounded
import com.twilighty.lmusic.ui.theme.LMusicTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import org.json.JSONObject
import timber.log.Timber

@AndroidEntryPoint
class YouTubeMusicLoginActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LMusicTheme {
                YouTubeMusicLoginScreen(onClose = { finish() })
            }
        }
    }

    companion object {
        /** Google's sign-in page, which hands the session to youtube.com and then music.youtube.com. */
        const val START_URL =
            "https://accounts.google.com/ServiceLogin?service=youtube&passive=true" +
                "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue" +
                "%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"
        const val HOME_URL = "https://music.youtube.com/"
        const val MUSIC_HOST = "music.youtube.com"
        const val SIGN_IN_INCOMPLETE = "Sign-in didn't complete. Wait for YouTube Music to load, then try again."
        const val MAX_AUTO_ATTEMPTS = 3
    }
}

/**
 * Google refuses sign-in from embedded WebViews, which it spots by the "; wv" and
 * "Version/x.y" tokens in the WebView user agent. Without them it is mobile Chrome's.
 */
internal fun browserUserAgent(webViewUserAgent: String): String =
    webViewUserAgent
        .replace("; wv", "")
        .replace(Regex(""" Version/\d+(\.\d+)*"""), "")

@HiltViewModel
class YouTubeMusicLoginViewModel @Inject constructor(
    private val repository: YouTubeMusicRepository,
) : ViewModel() {
    /** Checks the session with YouTube, then saves it. */
    suspend fun signIn(session: YouTubeMusicSession): YouTubeMusicAccountInfo = repository.signIn(session)
}

private data class YouTubeMusicWebUiState(
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isLoadingPage: Boolean = true,
    val pageProgress: Int = 0,
    val lastError: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeMusicLoginScreen(
    onClose: () -> Unit,
    viewModel: YouTubeMusicLoginViewModel = hiltViewModel(),
) {
    val snackbarHostState = remember { SnackbarHostState() }
    // webView is null once the screen is gone, so the toast uses the app's context.
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var webUiState by remember { mutableStateOf(YouTubeMusicWebUiState()) }
    var showExitDialog by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var hasCookies by remember { mutableStateOf(false) }
    var autoAttempts by remember { mutableStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            webView?.destroy()
            webView = null
        }
    }

    BackHandler {
        when {
            webView?.canGoBack() == true -> webView?.goBack()
            else -> showExitDialog = true
        }
    }

    fun musicCookie(): String {
        val manager = CookieManager.getInstance()
        manager.flush()
        // Only music.youtube.com's own cookies: mixing in youtube.com or accounts.google.com
        // values (last one wins) produced a session YouTube Music did not accept.
        return YouTubeMusicAuth.mergeCookies(manager.getCookie(YouTubeMusicLoginActivity.HOME_URL).orEmpty())
    }

    fun submit(cookie: String, page: JSONObject?, auto: Boolean) {
        val session = YouTubeMusicSession(
            cookie = cookie,
            dataSyncId = YouTubeMusicAuth.normalizeDataSyncId(page?.optString("syncId")),
            poToken = page?.optString("token").orEmpty().takeIf { it.length < 4000 }.orEmpty(),
            sessionIndex = page?.optString("sessionIndex").orEmpty().filter { it.isDigit() },
        )
        scope.launch {
            runCatching { viewModel.signIn(session) }
                .onSuccess { account ->
                    Toast.makeText(appContext, "Signed in to YouTube Music as ${account.name}", Toast.LENGTH_SHORT).show()
                    onClose()
                }
                .onFailure { error ->
                    Timber.w(error, "YouTube Music sign-in check failed")
                    saving = false
                    webUiState = webUiState.copy(lastError = YouTubeMusicLoginActivity.SIGN_IN_INCOMPLETE)
                    if (!auto) snackbarHostState.showSnackbar(YouTubeMusicLoginActivity.SIGN_IN_INCOMPLETE)
                }
        }
    }

    fun captureAndSubmit(auto: Boolean = false) {
        if (saving) return
        val cookie = musicCookie()
        hasCookies = YouTubeMusicAuth.hasLoginCookie(cookie)
        if (!hasCookies) {
            if (!auto) {
                val message = "Sign in with your Google account first. LMusic connects once YouTube Music opens."
                webUiState = webUiState.copy(lastError = message)
                scope.launch { snackbarHostState.showSnackbar(message) }
            }
            return
        }
        saving = true
        val view = webView
        val onMusicPage = view?.url?.let { Uri.parse(it).host } == YouTubeMusicLoginActivity.MUSIC_HOST
        if (view == null || !onMusicPage) {
            submit(cookie, null, auto)
            return
        }
        // DATASYNC_ID and SESSION_INDEX only exist in YouTube Music's page config.
        view.evaluateJavascript(CAPTURE_SCRIPT) { result ->
            val page = runCatching { JSONObject(result) }.getOrNull()
            submit(cookie, page, auto)
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Leave YouTube Music login?", fontFamily = GoogleSansRounded) },
            text = {
                Text(
                    "You are not signed in to YouTube Music in LMusic yet.",
                    fontFamily = GoogleSansRounded
                )
            },
            confirmButton = {
                TextButton(onClick = { showExitDialog = false; onClose() }) {
                    Text("Exit", fontFamily = GoogleSansRounded)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text("Stay", fontFamily = GoogleSansRounded)
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "YouTube Music",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    FilledIconButton(
                        modifier = Modifier.padding(start = 6.dp),
                        onClick = {
                            if (webView?.canGoBack() == true) webView?.goBack() else showExitDialog = true
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            BottomAppBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 4.dp,
                actions = {
                    FilledIconButton(
                        modifier = Modifier.padding(start = 10.dp),
                        onClick = { webView?.goBack() },
                        enabled = webUiState.canGoBack && !saving,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Page back")
                    }
                    FilledIconButton(
                        modifier = Modifier.padding(start = 8.dp),
                        onClick = { webView?.goForward() },
                        enabled = webUiState.canGoForward && !saving,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Page forward")
                    }
                    FilledIconButton(
                        modifier = Modifier.padding(start = 8.dp),
                        onClick = { webView?.reload() },
                        enabled = !saving,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                    FilledIconButton(
                        modifier = Modifier.padding(start = 8.dp),
                        onClick = { webView?.loadUrl(YouTubeMusicLoginActivity.HOME_URL) },
                        enabled = !saving,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(Icons.Rounded.Home, contentDescription = "YouTube Music home")
                    }
                },
                floatingActionButton = {
                    // Fallback for when the automatic check did not run; it stays muted until
                    // the YouTube Music cookies exist and explains why when tapped early.
                    SmallExtendedFloatingActionButton(
                        onClick = { captureAndSubmit(auto = false) },
                        shape = CircleShape,
                        containerColor = if (hasCookies) MaterialTheme.colorScheme.tertiaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = if (hasCookies) MaterialTheme.colorScheme.onTertiaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        if (saving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        } else {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (saving) "Saving" else "Done",
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (webUiState.isLoadingPage) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    progress = { (webUiState.pageProgress / 100f).coerceIn(0f, 1f) }
                )
            }
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Text(
                    text = if (hasCookies) {
                        "Signed in. LMusic connects as soon as YouTube Music has loaded; tap Done if it doesn't. The session is only stored on this device."
                    } else {
                        "Sign in with your Google account. LMusic connects on its own once YouTube Music opens, and only stores the session on this device."
                    },
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = GoogleSansRounded,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            webUiState.lastError?.let { errorText ->
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = errorText,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = GoogleSansRounded,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                webUiState = webUiState.copy(lastError = null)
                                webView?.reload()
                            }
                        ) {
                            Text("Retry", fontFamily = GoogleSansRounded)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                userAgentString = browserUserAgent(WebSettings.getDefaultUserAgent(context))
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                allowFileAccess = false
                                allowContentAccess = false
                                javaScriptCanOpenWindowsAutomatically = false
                                setSupportMultipleWindows(false)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                settings.safeBrowsingEnabled = true
                            }
                            // Google also rejects sign-in when WebView sends X-Requested-With: <package>.
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    webUiState = webUiState.copy(
                                        isLoadingPage = newProgress < 100,
                                        pageProgress = newProgress,
                                        canGoBack = view?.canGoBack() == true,
                                        canGoForward = view?.canGoForward() == true
                                    )
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String?) {
                                    webUiState = webUiState.copy(
                                        isLoadingPage = false,
                                        canGoBack = view.canGoBack(),
                                        canGoForward = view.canGoForward()
                                    )
                                    val cookie = musicCookie()
                                    hasCookies = YouTubeMusicAuth.hasLoginCookie(cookie)
                                    val onMusic = url?.let { Uri.parse(it).host } == YouTubeMusicLoginActivity.MUSIC_HOST
                                    if (onMusic && hasCookies && !saving &&
                                        autoAttempts < YouTubeMusicLoginActivity.MAX_AUTO_ATTEMPTS
                                    ) {
                                        autoAttempts++
                                        captureAndSubmit(auto = true)
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    super.onReceivedError(view, request, error)
                                    if (request?.isForMainFrame == true) {
                                        webUiState = webUiState.copy(
                                            lastError = error?.description?.toString()?.ifBlank { "Page failed to load" }
                                                ?: "Page failed to load",
                                            isLoadingPage = false
                                        )
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?,
                                ) {
                                    super.onReceivedHttpError(view, request, errorResponse)
                                    if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                                        webUiState = webUiState.copy(
                                            lastError = "Page failed to load (${errorResponse?.statusCode})",
                                            isLoadingPage = false
                                        )
                                    }
                                }
                            }
                            loadUrl(YouTubeMusicLoginActivity.START_URL)
                            webView = this
                        }
                    }
                )
            }
        }
    }
}

/** Returns YouTube Music's page config values as an object (evaluateJavascript hands back its JSON). */
private const val CAPTURE_SCRIPT = """
(function(){
  var out = { syncId: '', sessionIndex: '', token: '' };
  try {
    var get = function(key) {
      if (window.ytcfg && window.ytcfg.get) { var v = window.ytcfg.get(key); if (v !== undefined && v !== null) return v; }
      var cfg = window.yt && window.yt.config_ ? window.yt.config_ : {};
      return cfg[key];
    };
    out.syncId = String(get('DATASYNC_ID') || get('DELEGATED_SESSION_ID') || '');
    var index = get('SESSION_INDEX');
    out.sessionIndex = (index === undefined || index === null) ? '' : String(index);
    var token = get('PO_TOKEN');
    if (typeof token === 'string') out.token = token;
  } catch (e) {}
  return out;
})()
"""
