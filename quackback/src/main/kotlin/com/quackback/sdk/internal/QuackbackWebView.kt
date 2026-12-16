package com.quackback.sdk.internal
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.*
import com.quackback.sdk.QuackbackConfig
import com.quackback.sdk.QuackbackEvent

internal interface WebViewEventListener { fun onEvent(event: QuackbackEvent, data: Map<String, Any>) }

@SuppressLint("SetJavaScriptEnabled")
internal class QuackbackWebViewManager(private val config: QuackbackConfig) {
    var webView: WebView? = null; private set
    var listener: WebViewEventListener? = null
    private var isReady = false
    private val pending = mutableListOf<String>()

    fun loadIfNeeded(ctx: Context) {
        if (webView != null) return
        val wv = WebView(ctx).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(v: WebView?, u: String?, f: android.graphics.Bitmap?) { v?.evaluateJavascript(JSBridge.bridgeScript, null) }
                override fun shouldOverrideUrlLoading(v: WebView?, r: WebResourceRequest?): Boolean {
                    val url = r?.url ?: return false
                    if (url.host != Uri.parse(config.instanceUrl).host) { ctx.startActivity(Intent(Intent.ACTION_VIEW, url)); return true }
                    return false
                }
            }
            addJavascriptInterface(Bridge(), "QuackbackBridge")
        }
        wv.loadUrl(config.widgetURL); webView = wv
    }

    /** Run a command in the widget. Commands wait, in order, until the widget is ready. Main thread only. */
    fun execute(js: String) { if (!isReady) { pending.add(js); return }; webView?.evaluateJavascript(js, null) }
    fun tearDown() { webView?.removeJavascriptInterface("QuackbackBridge"); webView?.stopLoading(); webView?.destroy(); webView = null; isReady = false; pending.clear() }

    private inner class Bridge {
        @JavascriptInterface fun onEvent(json: String) {
            val p = JSBridge.parseEvent(json) ?: return
            if (p.event == QuackbackEvent.READY) {
                webView?.post {
                    isReady = true
                    config.locale?.let { webView?.evaluateJavascript(JSBridge.localeCommand(it), null) }
                    pending.forEach { cmd -> webView?.evaluateJavascript(cmd, null) }
                    pending.clear()
                }
            }
            webView?.post { listener?.onEvent(p.event, p.data) }
        }
    }
}
