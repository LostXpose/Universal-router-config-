package com.example.feature.adminportal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.HttpAuthHandler
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.domain.model.DetectedRouter
import com.example.core.domain.model.RouterCredentials
import com.example.core.router.portal.AdminPanelUrlValidator
import com.example.core.router.portal.PortalUrlValidationResult
import com.example.core.router.portal.RouterPortalDirectory
import com.example.core.security.SessionAuthState
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.launch

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouterAdminPortalScreen(
    router: DetectedRouter?,
    gatewayIp: String?,
    initialUrlOverride: String?,
    sessionState: SessionAuthState,
    onLoadVaultCredentials: suspend () -> RouterCredentials?,
    onBack: () -> Unit,
    onOpenSecurityCenter: () -> Unit,
    enableEmbeddedWebView: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val defaultTargetUrl = remember(initialUrlOverride, router, gatewayIp) {
        val candidate = initialUrlOverride?.takeIf { it.isNotBlank() }
            ?: router?.managementUrl?.takeIf { it.isNotBlank() }
            ?: gatewayIp?.let { gw ->
                if (router?.supportsHttps == true) "https://$gw" else "http://$gw"
            }
            ?: "http://192.168.1.1"
        AdminPanelUrlValidator.normalizeUserInput(candidate, preferHttps = router?.supportsHttps == true)
    }

    var addressInput by remember(defaultTargetUrl) { mutableStateOf(defaultTargetUrl) }
    var activeLoadUrl by remember(defaultTargetUrl) { mutableStateOf(defaultTargetUrl) }
    var currentPageTitle by remember { mutableStateOf(router?.brand ?: "Router Web Admin") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var desktopMode by remember { mutableStateOf(false) }
    var webError by remember { mutableStateOf<String?>(null) }
    var blockedNotice by remember { mutableStateOf<String?>(null) }
    var webViewUnavailable by remember { mutableStateOf(false) }

    var showPresetsSheet by remember { mutableStateOf(false) }
    var showVaultDialog by remember { mutableStateOf(false) }
    var cachedVaultCreds by remember { mutableStateOf<RouterCredentials?>(null) }
    var httpAuthPrompt by remember { mutableStateOf<HttpAuthPromptState?>(null) }
    var sslPrompt by remember { mutableStateOf<SslPromptState?>(null) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(sessionState.isSessionActive) {
        cachedVaultCreds = if (sessionState.isSessionActive) {
            runCatching { onLoadVaultCredentials() }.getOrNull()
        } else {
            null
        }
    }

    fun navigateToInput(raw: String, preferHttps: Boolean = activeLoadUrl.startsWith("https://", ignoreCase = true)) {
        when (val validation = AdminPanelUrlValidator.validate(raw, preferHttps = preferHttps)) {
            is PortalUrlValidationResult.ValidLocalRouterUrl -> {
                blockedNotice = null
                webError = null
                addressInput = validation.normalizedUrl
                activeLoadUrl = validation.normalizedUrl
                webViewRef?.loadUrl(validation.normalizedUrl)
            }
            is PortalUrlValidationResult.BlockedExternalHost -> {
                blockedNotice = "Blocked external host '${validation.host}'. In-app Admin Portal only loads local router IPs (e.g. 192.168.x.x) and vendor portal domains."
            }
            is PortalUrlValidationResult.InvalidInput -> {
                scope.launch { snackbarHostState.showSnackbar(validation.reason) }
            }
        }
    }

    fun switchScheme(useHttps: Boolean) {
        val stripped = addressInput
            .trim()
            .removePrefix("https://")
            .removePrefix("http://")
        val target = if (useHttps) "https://$stripped" else "http://$stripped"
        navigateToInput(target, preferHttps = useHttps)
    }

    fun openExternally(url: String) {
        val validated = AdminPanelUrlValidator.validate(url)
        val safeTarget = when (validated) {
            is PortalUrlValidationResult.ValidLocalRouterUrl -> validated.normalizedUrl
            else -> url
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeTarget))
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("No browser app available to open $safeTarget.") }
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    if (showPresetsSheet) {
        BrandPortalPresetsSheet(
            presets = remember(router?.adapterId, gatewayIp) {
                RouterPortalDirectory.presetsFor(router?.adapterId, gatewayIp)
            },
            onSelectUrl = { selectedUrl -> navigateToInput(selectedUrl) },
            onDismiss = { showPresetsSheet = false }
        )
    }

    if (showVaultDialog) {
        VaultQuickCopyDialog(
            credentials = cachedVaultCreds,
            onCopyText = { label, value ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
                scope.launch { snackbarHostState.showSnackbar("$label copied to clipboard for router login.") }
            },
            onOpenSecurityCenter = onOpenSecurityCenter,
            onDismiss = { showVaultDialog = false }
        )
    }

    httpAuthPrompt?.let { prompt ->
        RouterHttpAuthDialog(
            state = prompt,
            vaultCredentials = cachedVaultCreds,
            onSubmit = { user, pass ->
                prompt.handler.proceed(user, pass)
                httpAuthPrompt = null
            },
            onDismiss = {
                prompt.handler.cancel()
                httpAuthPrompt = null
            }
        )
    }

    sslPrompt?.let { prompt ->
        LocalSslConsentDialog(
            state = prompt,
            onTrustForSession = {
                prompt.handler.proceed()
                sslPrompt = null
            },
            onCancel = {
                prompt.handler.cancel()
                sslPrompt = null
                webError = "HTTPS certificate declined for ${prompt.host}. Try HTTP or trust the local router certificate."
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = currentPageTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeLoadUrl,
                            style = MonoTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_portal_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showPresetsSheet = true },
                        modifier = Modifier.testTag("admin_portal_presets_button")
                    ) {
                        Icon(Icons.Rounded.Apps, contentDescription = "All Router Portals & Default Logins")
                    }
                    IconButton(
                        onClick = { showVaultDialog = true },
                        modifier = Modifier.testTag("admin_portal_vault_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = "Vault Credentials Quick-Copy",
                            tint = if (sessionState.isSessionActive) StatusSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            desktopMode = !desktopMode
                            webViewRef?.let { wv ->
                                wv.settings.userAgentString = if (desktopMode) DESKTOP_USER_AGENT else null
                                wv.reload()
                            }
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (desktopMode) "Desktop view enabled for full router UI" else "Mobile view restored"
                                )
                            }
                        },
                        modifier = Modifier.testTag("admin_portal_desktop_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Computer,
                            contentDescription = "Toggle Desktop View",
                            tint = if (desktopMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { openExternally(activeLoadUrl) },
                        modifier = Modifier.testTag("admin_portal_external_browser")
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Open in Browser")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("admin_portal_screen")
        ) {
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = addressInput,
                            onValueChange = { addressInput = it },
                            label = { Text("Router IP or Portal URL") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (activeLoadUrl.startsWith("https://", ignoreCase = true)) {
                                        Icons.Rounded.Lock
                                    } else {
                                        Icons.Rounded.LockOpen
                                    },
                                    contentDescription = null,
                                    tint = if (activeLoadUrl.startsWith("https://", ignoreCase = true)) {
                                        StatusSuccess
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { navigateToInput(addressInput) }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_portal_url_input")
                        )
                        Button(
                            onClick = { navigateToInput(addressInput) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            modifier = Modifier.testTag("admin_portal_go_button")
                        ) {
                            Text("Open")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { webViewRef?.goBack() },
                            enabled = canGoBack,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Web Back", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { webViewRef?.goForward() },
                            enabled = canGoForward,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Web Forward", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                webError = null
                                webViewRef?.reload() ?: navigateToInput(addressInput)
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("admin_portal_reload_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reload", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                CookieManager.getInstance().removeAllCookies(null)
                                CookieManager.getInstance().flush()
                                webViewRef?.clearCache(true)
                                scope.launch { snackbarHostState.showSnackbar("Cleared router portal cookies and cache.") }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = "Clear Web Session", modifier = Modifier.size(18.dp))
                        }

                        val isHttpsActive = activeLoadUrl.startsWith("https://", ignoreCase = true)
                        FilterChip(
                            selected = !isHttpsActive,
                            onClick = { switchScheme(useHttps = false) },
                            label = { Text("HTTP") }
                        )
                        FilterChip(
                            selected = isHttpsActive,
                            onClick = { switchScheme(useHttps = true) },
                            label = { Text("HTTPS") }
                        )

                        val quickTargets = remember(gatewayIp) {
                            buildList {
                                if (!gatewayIp.isNullOrBlank()) add(gatewayIp)
                                add("192.168.0.1")
                                add("192.168.1.1")
                                add("192.168.31.1")
                                add("192.168.8.1")
                                add("192.168.88.1")
                                add("tplinkwifi.net")
                                add("tendawifi.com")
                                add("router.asus.com")
                            }.distinct()
                        }
                        quickTargets.forEach { target ->
                            AssistChip(
                                onClick = { navigateToInput(target, preferHttps = false) },
                                label = { Text(target, style = MonoTextStyle) }
                            )
                        }
                    }
                }
            }

            if (isLoading && loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            blockedNotice?.let { notice ->
                Surface(
                    color = StatusWarning.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_portal_blocked_banner")
                ) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (enableEmbeddedWebView && !webViewUnavailable) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("admin_portal_webview"),
                        factory = { ctx ->
                            runCatching {
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    settings.apply {
                                        javaScriptEnabled = true
                                        domStorageEnabled = true
                                        useWideViewPort = true
                                        loadWithOverviewMode = true
                                        builtInZoomControls = true
                                        displayZoomControls = false
                                        @Suppress("DEPRECATION")
                                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            loadProgress = newProgress
                                        }

                                        override fun onReceivedTitle(view: WebView?, title: String?) {
                                            if (!title.isNullOrBlank()) {
                                                currentPageTitle = title
                                            }
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val target = request?.url?.toString().orEmpty()
                                            return when (val res = AdminPanelUrlValidator.validate(target)) {
                                                is PortalUrlValidationResult.ValidLocalRouterUrl -> {
                                                    blockedNotice = null
                                                    false
                                                }
                                                is PortalUrlValidationResult.BlockedExternalHost -> {
                                                    blockedNotice = "Blocked external link to ${res.host}. Only local router networks are permitted in-app."
                                                    true
                                                }
                                                is PortalUrlValidationResult.InvalidInput -> true
                                            }
                                        }

                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            isLoading = true
                                            webError = null
                                            if (!url.isNullOrBlank()) {
                                                addressInput = url
                                                activeLoadUrl = url
                                            }
                                            canGoBack = view?.canGoBack() == true
                                            canGoForward = view?.canGoForward() == true
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            isLoading = false
                                            canGoBack = view?.canGoBack() == true
                                            canGoForward = view?.canGoForward() == true
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                isLoading = false
                                                webError = error?.description?.toString()
                                                    ?: "Could not reach router admin panel at $activeLoadUrl."
                                            }
                                        }

                                        override fun onReceivedHttpAuthRequest(
                                            view: WebView?,
                                            handler: HttpAuthHandler?,
                                            host: String?,
                                            realm: String?
                                        ) {
                                            if (handler == null) return
                                            val safeHost = host.orEmpty()
                                            if (!AdminPanelUrlValidator.isLocalRouterHost(safeHost)) {
                                                handler.cancel()
                                                return
                                            }
                                            httpAuthPrompt = HttpAuthPromptState(
                                                host = safeHost,
                                                realm = realm.orEmpty(),
                                                handler = handler
                                            )
                                        }

                                        override fun onReceivedSslError(
                                            view: WebView?,
                                            handler: SslErrorHandler?,
                                            error: SslError?
                                        ) {
                                            if (handler == null) return
                                            val errUrl = error?.url.orEmpty()
                                            val host = runCatching { Uri.parse(errUrl).host }.getOrNull().orEmpty()
                                            if (!AdminPanelUrlValidator.isLocalRouterHost(host)) {
                                                handler.cancel()
                                                return
                                            }
                                            sslPrompt = SslPromptState(
                                                host = host,
                                                url = errUrl,
                                                primaryError = error?.primaryError ?: SslError.SSL_UNTRUSTED,
                                                handler = handler
                                            )
                                        }
                                    }
                                    webViewRef = this
                                    loadUrl(activeLoadUrl)
                                }
                            }.getOrElse {
                                webViewUnavailable = true
                                WebView(ctx)
                            }
                        }
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Router,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.size(12.dp))
                        Text(
                            text = "Ready for $activeLoadUrl",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = "Tap All Router Portals (top bar) to pick any router brand or open in your device browser.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                webError?.let { errText ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("admin_portal_error_overlay")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = StatusError,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = "Unable to Reach Router Admin Panel",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = "$errText\nEnsure your phone is connected to the router's Wi-Fi, or try switching between HTTP / HTTPS / port :8080.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.size(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { switchScheme(useHttps = false) }) {
                                    Text("Try HTTP")
                                }
                                OutlinedButton(onClick = { switchScheme(useHttps = true) }) {
                                    Text("Try HTTPS")
                                }
                            }
                            Spacer(Modifier.size(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = {
                                    val hostOnly = addressInput
                                        .removePrefix("http://")
                                        .removePrefix("https://")
                                        .substringBefore("/")
                                        .substringBefore(":")
                                    navigateToInput("http://$hostOnly:8080")
                                }) {
                                    Text("Try :8080")
                                }
                                OutlinedButton(onClick = { showPresetsSheet = true }) {
                                    Text("Brand Portals")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
