package com.aideck.mobile.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.HttpAuthHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.aideck.mobile.data.ProxySettings
import com.aideck.mobile.data.WebAccount
import java.util.concurrent.Executor

class WebPoolManager(
    private val context: Context,
    private val onLaunchFileChooser: (Intent, ValueCallback<Array<Uri>>) -> Unit
) {
    private val pool = LinkedHashMap<String, WebView>()
    private val accountMap = mutableMapOf<String, WebAccount>()
    private val mainExecutor = Executor { runnable -> runnable.run() }

    var activeProxySummary: String = "Direct"
        private set

    fun isMultiProfileSupported(): Boolean =
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    fun isProxyOverrideSupported(): Boolean =
        WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)

    @SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
    fun getOrCreateWebView(
        account: WebAccount,
        onPageStateChanged: (url: String, progress: Int) -> Unit
    ): WebView {
        accountMap[account.id] = account
        applyProxyForAccount(account.proxy)

        pool[account.id]?.let { existing ->
            (existing.parent as? ViewGroup)?.removeView(existing)
            applyUserAgent(existing, account.desktopMode)
            return existing
        }

        val webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        if (isMultiProfileSupported()) {
            try {
                WebViewCompat.setProfile(webView, account.profileName)
            } catch (_: Exception) {
                // Falls back to default WebView profile if profile creation fails
            }
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
        }
        applyUserAgent(webView, account.desktopMode)

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                val scheme = uri.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") {
                    return false
                }
                return try {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    true
                } catch (_: Exception) {
                    true
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                onPageStateChanged(url ?: account.url, 100)
            }

            override fun onReceivedHttpAuthRequest(
                view: WebView,
                handler: HttpAuthHandler,
                host: String,
                realm: String
            ) {
                val currentProxy = accountMap[account.id]?.proxy ?: account.proxy
                if (currentProxy.isEnabled && currentProxy.username.isNotBlank()) {
                    handler.proceed(currentProxy.username, currentProxy.password)
                } else {
                    super.onReceivedHttpAuthRequest(view, handler, host, realm)
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onPageStateChanged(view?.url ?: account.url, newProgress)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                return try {
                    val intent = fileChooserParams.createIntent()
                    onLaunchFileChooser(intent, filePathCallback)
                    true
                } catch (_: Exception) {
                    filePathCallback.onReceiveValue(null)
                    false
                }
            }
        }

        webView.loadUrl(account.url)
        pool[account.id] = webView
        return webView
    }

    private fun applyUserAgent(webView: WebView, desktopMode: Boolean) {
        val defaultUa = WebSettings.getDefaultUserAgent(context)
        val targetUa = if (desktopMode) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        } else {
            // Strip "; wv" token so standard mobile web apps render properly
            defaultUa.replace("; wv", "")
        }
        if (webView.settings.userAgentString != targetUa) {
            webView.settings.userAgentString = targetUa
        }
    }

    @SuppressLint("RequiresFeature")
    fun applyProxyForAccount(proxy: ProxySettings) {
        if (!isProxyOverrideSupported()) {
            activeProxySummary = "Proxy API unsupported"
            return
        }
        try {
            val controller = ProxyController.getInstance()
            if (proxy.isEnabled) {
                val config = ProxyConfig.Builder()
                    .addProxyRule(proxy.toWebViewRule())
                    .addBypassRule("<local>")
                    .build()
                controller.setProxyOverride(config, mainExecutor) {}
                activeProxySummary = proxy.summary()
            } else {
                controller.clearProxyOverride(mainExecutor) {}
                activeProxySummary = "Direct"
            }
        } catch (_: Exception) {
            activeProxySummary = "Proxy error"
        }
    }

    fun reload(accountId: String) {
        pool[accountId]?.reload()
    }

    fun goBack(accountId: String): Boolean {
        val wv = pool[accountId] ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun loadHome(account: WebAccount) {
        pool[account.id]?.loadUrl(account.url)
    }

    fun unloadWebView(accountId: String) {
        accountMap.remove(accountId)
        pool.remove(accountId)?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
    }

    @SuppressLint("RequiresFeature")
    fun deleteProfile(account: WebAccount) {
        unloadWebView(account.id)
        if (isMultiProfileSupported()) {
            try {
                ProfileStore.getInstance().deleteProfile(account.profileName)
            } catch (_: Exception) {
                // Ignore if profile was never materialized on disk
            }
        }
    }

    fun destroyAll() {
        pool.values.forEach { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
        pool.clear()
    }
}
