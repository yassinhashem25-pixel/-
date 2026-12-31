package com.example.ui.webview

import android.net.Uri

sealed interface UrlDecision {
    data object LoadInWebView : UrlDecision
    data class OpenExternal(val uri: Uri) : UrlDecision
    data object Block : UrlDecision
}

object WebAppConfig {
    const val HOME_URL = "https://gleaming-daifuku-53b054.netlify.app/"
    private const val PRIMARY_HOST = "gleaming-daifuku-53b054.netlify.app"

    private val ALLOWED_EXTERNAL_SCHEMES = setOf(
        "tel",
        "mailto",
        "sms",
        "whatsapp",
        "geo",
    )

    private val BLOCKED_SCHEMES = setOf(
        "javascript",
        "file",
        "data",
        "content",
        "intent",
        "blob",
    )

    fun classifyUrl(uri: Uri?, isForMainFrame: Boolean = true): UrlDecision {
        if (uri == null) return UrlDecision.Block
        val scheme = uri.scheme?.lowercase() ?: return UrlDecision.Block
        if (scheme in BLOCKED_SCHEMES) return UrlDecision.Block

        if (scheme in ALLOWED_EXTERNAL_SCHEMES) {
            return if (isForMainFrame) UrlDecision.OpenExternal(uri) else UrlDecision.Block
        }

        if (scheme == "https" || scheme == "http") {
            val host = uri.host?.lowercase() ?: return UrlDecision.Block
            if (!isForMainFrame) {
                return if (scheme == "https") UrlDecision.LoadInWebView else UrlDecision.Block
            }
            val isPrimarySite = host == PRIMARY_HOST || host.endsWith(".$PRIMARY_HOST")
            return if (isPrimarySite && scheme == "https") {
                UrlDecision.LoadInWebView
            } else {
                UrlDecision.OpenExternal(uri)
            }
        }

        return UrlDecision.Block
    }

    fun isSafeExternalDownloadUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase()
        return scheme == "https" && !uri.host.isNullOrBlank()
    }
}
