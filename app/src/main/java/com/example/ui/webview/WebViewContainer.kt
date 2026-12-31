package com.example.ui.webview

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

class WebViewController {
    internal var webView: WebView? = null
    internal var onRecreateRequested: ((loadHome: Boolean) -> Unit)? = null
    internal var isRenderProcessDead: Boolean = false

    fun goBack(): Boolean {
        val view = webView ?: return false
        return if (!isRenderProcessDead && view.canGoBack()) {
            view.goBack()
            true
        } else {
            false
        }
    }

    fun goHome() {
        if (isRenderProcessDead) {
            onRecreateRequested?.invoke(true)
            return
        }
        webView?.loadUrl(WebAppConfig.HOME_URL)
    }

    fun loadUrl(url: String) {
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val safeUrl = if (WebAppConfig.classifyUrl(parsed, isForMainFrame = true) is UrlDecision.LoadInWebView) {
            url
        } else {
            WebAppConfig.HOME_URL
        }
        if (isRenderProcessDead) {
            onRecreateRequested?.invoke(safeUrl == WebAppConfig.HOME_URL)
            return
        }
        webView?.loadUrl(safeUrl)
    }

    fun reload() {
        if (isRenderProcessDead) {
            onRecreateRequested?.invoke(false)
            return
        }
        val view = webView ?: return
        val current = view.url
        if (current.isNullOrBlank() || (!current.startsWith("https://") && !current.startsWith("http://"))) {
            view.loadUrl(WebAppConfig.HOME_URL)
        } else {
            view.reload()
        }
    }

    fun currentUrl(): String {
        val current = webView?.url
        return if (!current.isNullOrBlank() && (current.startsWith("https://") || current.startsWith("http://"))) {
            current
        } else {
            WebAppConfig.HOME_URL
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewContainer(
    controller: WebViewController,
    onPageStarted: (url: String?, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onProgressChanged: (progress: Int) -> Unit,
    onPageFinished: (url: String?, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onTitleChanged: (title: String?) -> Unit,
    onMainFrameError: (description: String?) -> Unit,
    onSslError: () -> Unit,
    onExternalOpenFailed: () -> Unit,
    onDownloadRequested: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnPageStarted by rememberUpdatedState(onPageStarted)
    val currentOnProgressChanged by rememberUpdatedState(onProgressChanged)
    val currentOnPageFinished by rememberUpdatedState(onPageFinished)
    val currentOnTitleChanged by rememberUpdatedState(onTitleChanged)
    val currentOnMainFrameError by rememberUpdatedState(onMainFrameError)
    val currentOnSslError by rememberUpdatedState(onSslError)
    val currentOnExternalOpenFailed by rememberUpdatedState(onExternalOpenFailed)
    val currentOnDownloadRequested by rememberUpdatedState(onDownloadRequested)

    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var lastSafeUrl by remember { mutableStateOf(WebAppConfig.HOME_URL) }
    var consecutiveRenderCrashes by remember { mutableIntStateOf(0) }

    val singleFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        pendingFileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        pendingFileCallback = null
    }

    val multiFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        pendingFileCallback?.onReceiveValue(
            if (uris.isNotEmpty()) uris.toTypedArray() else null,
        )
        pendingFileCallback = null
    }

    val webViewDestroyed = remember(webViewGeneration) { booleanArrayOf(false) }

    val webView = remember(context, webViewGeneration) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(android.graphics.Color.parseColor("#1B2026"))
            isVerticalScrollBarEnabled = true
            isHorizontalScrollBarEnabled = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Keep the visible renderer prioritized so the OS does not kill it prematurely (code -1)
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
            }

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                javaScriptCanOpenWindowsAutomatically = false
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_DEFAULT
                // Hardened WebView security settings
                allowFileAccess = false
                allowContentAccess = true
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
            }

            val webViewInstance = this
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(webViewInstance, true)
            }

            addJavascriptInterface(object {
                private var reg: com.google.firebase.firestore.ListenerRegistration? = null
                private fun doc(): com.google.firebase.firestore.DocumentReference? {
                    val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid ?: return null
                    return com.google.firebase.firestore.FirebaseFirestore
                        .getInstance(webViewInstance.context.getString(com.example.R.string.firestore_database_id))
                        .collection("users").document(uid).collection("qc").document("data")
                }

                @android.webkit.JavascriptInterface
                fun start() {
                    reg?.remove()
                    reg = doc()?.addSnapshotListener { snap, error ->
                        if (error != null) {
                            android.widget.Toast.makeText(webViewInstance.context, "المزامنة: ${error.code}", android.widget.Toast.LENGTH_LONG).show()
                        } else if (snap != null && (snap.exists() || !snap.metadata.isFromCache)) {
                            val json = org.json.JSONObject.quote(snap.getString("json") ?: "")
                            webViewInstance.evaluateJavascript("window.cloudIn($json)", null)
                        }
                    }
                }

                @android.webkit.JavascriptInterface
                fun push(json: String) {
                    doc()?.set(mapOf("json" to json))
                }
            }, "Cloud")

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): android.webkit.WebResourceResponse? {
                    val u = request.url
                    if (u.host == "unique-cendol-ad3288.netlify.app" && (u.path == "/" || u.path == "/index.html")) {
                        return android.webkit.WebResourceResponse("text/html", "UTF-8", view.context.assets.open("index.html"))
                    }
                    return null
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val uri = request?.url ?: return true
                    val isMainFrame = request.isForMainFrame
                    return when (val decision = WebAppConfig.classifyUrl(uri, isMainFrame)) {
                        UrlDecision.LoadInWebView -> false
                        is UrlDecision.OpenExternal -> {
                            openExternalUri(context, decision.uri, currentOnExternalOpenFailed)
                            true
                        }
                        UrlDecision.Block -> true
                    }
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    currentOnPageStarted(url, view?.canGoBack() == true, view?.canGoForward() == true)
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    super.onPageCommitVisible(view, url)
                    currentOnProgressChanged(85)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (!url.isNullOrBlank() && (url.startsWith("https://") || url.startsWith("http://"))) {
                        lastSafeUrl = url
                        consecutiveRenderCrashes = 0
                    }
                    currentOnPageFinished(url, view?.canGoBack() == true, view?.canGoForward() == true)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        val description = error?.description?.toString()
                        val isAborted = description?.contains("ERR_ABORTED", ignoreCase = true) == true
                        if (!isAborted) {
                            currentOnMainFrameError(description)
                        }
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    handler?.cancel()
                    currentOnSslError()
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                ): Boolean {
                    controller.isRenderProcessDead = true
                    if (view != null && !webViewDestroyed[0]) {
                        webViewDestroyed[0] = true
                        runCatching {
                            (view.parent as? ViewGroup)?.removeView(view)
                            view.destroy()
                        }
                    }
                    consecutiveRenderCrashes += 1
                    val wasKilledBySystem = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        detail?.didCrash() == false
                    if (consecutiveRenderCrashes <= 2 && (wasKilledBySystem || consecutiveRenderCrashes == 1)) {
                        webViewGeneration += 1
                    } else {
                        currentOnMainFrameError("renderer_process_gone")
                    }
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    currentOnProgressChanged(newProgress)
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    currentOnTitleChanged(title)
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    pendingFileCallback?.onReceiveValue(null)
                    pendingFileCallback = filePathCallback
                    val mimeTypes = fileChooserParams?.acceptTypes
                        ?.filter { it.isNotBlank() && it.contains("/") }
                        ?.toTypedArray()
                        ?.takeIf { it.isNotEmpty() }
                        ?: arrayOf("*/*")
                    val allowMultiple =
                        fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE

                    return try {
                        if (allowMultiple) {
                            multiFilePicker.launch(mimeTypes)
                        } else {
                            singleFilePicker.launch(mimeTypes)
                        }
                        true
                    } catch (_: ActivityNotFoundException) {
                        pendingFileCallback?.onReceiveValue(null)
                        pendingFileCallback = null
                        false
                    }
                }
            }

            setDownloadListener { url, _, _, _, _ ->
                if (WebAppConfig.isSafeExternalDownloadUrl(url)) {
                    currentOnDownloadRequested()
                    openExternalUri(context, Uri.parse(url), currentOnExternalOpenFailed)
                }
            }

            loadUrl(lastSafeUrl)
        }
    }

    DisposableEffect(lifecycleOwner, webView) {
        controller.webView = webView
        controller.isRenderProcessDead = false
        controller.onRecreateRequested = { loadHome ->
            if (loadHome) {
                lastSafeUrl = WebAppConfig.HOME_URL
            }
            consecutiveRenderCrashes = 0
            webViewGeneration += 1
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (!controller.isRenderProcessDead && !webViewDestroyed[0]) webView.onResume()
                Lifecycle.Event.ON_PAUSE -> if (!controller.isRenderProcessDead && !webViewDestroyed[0]) webView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            if (controller.webView === webView) {
                controller.webView = null
                controller.onRecreateRequested = null
            }
            if (!webViewDestroyed[0]) {
                webViewDestroyed[0] = true
                runCatching {
                    (webView.parent as? ViewGroup)?.removeView(webView)
                    webView.stopLoading()
                    webView.destroy()
                }
            }
        }
    }

    key(webViewGeneration) {
        AndroidView(
            factory = { webView },
            modifier = modifier,
        )
    }
}

private fun openExternalUri(
    context: Context,
    uri: Uri,
    onFailure: () -> Unit,
) {
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onFailure()
    }
}
