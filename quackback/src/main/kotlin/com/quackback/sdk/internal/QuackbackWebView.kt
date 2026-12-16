package com.quackback.sdk.internal
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.*
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.quackback.sdk.QuackbackConfig
import com.quackback.sdk.QuackbackEvent

internal interface WebViewEventListener { fun onEvent(event: QuackbackEvent, data: Map<String, Any>) }

/**
 * Owns the widget WebView. Main thread only.
 *
 * The WebView outlives activities, so it is built on a context wrapper that
 * points at the activity showing the panel and at the application otherwise.
 */
@SuppressLint("SetJavaScriptEnabled")
internal class QuackbackWebViewManager(private val config: QuackbackConfig, private val appContext: Context) {
    var webView: WebView? = null; private set
    var listener: WebViewEventListener? = null
    private val main = Handler(Looper.getMainLooper())
    private val context = MutableContextWrapper(appContext)
    private var session = WidgetSession(config.locale)
    private var documentStartBridge = false

    fun loadIfNeeded() {
        if (webView != null) return
        val wv = WebView(context).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(v: WebView?, u: String?, f: android.graphics.Bitmap?) {
                    session.pageWillLoad()
                    if (!documentStartBridge) v?.evaluateJavascript(JSBridge.bridgeScript, null)
                }
                override fun shouldOverrideUrlLoading(v: WebView?, r: WebResourceRequest?): Boolean {
                    val url = r?.url ?: return false
                    if (url.host == Uri.parse(config.instanceUrl).host) return false
                    openExternal(url); return true
                }
            }
            addJavascriptInterface(Bridge(), "QuackbackBridge")
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val u = Uri.parse(config.instanceUrl)
            val origin = "${u.scheme}://${u.host}" + (if (u.port != -1) ":${u.port}" else "")
            WebViewCompat.addDocumentStartJavaScript(wv, JSBridge.bridgeScript, setOf(origin))
            documentStartBridge = true
        }
        wv.loadUrl(config.widgetURL); webView = wv
    }

    /** Point the WebView at the activity showing it, or back at the application (null). */
    fun attachTo(activity: Context?) { context.baseContext = activity ?: appContext }

    fun identify(command: String) = run(session.identify(command))
    fun updateMetadata(patch: Map<String, String?>) = run(session.updateMetadata(patch))
    fun open(command: String) = run(session.open(command))
    fun setShown(shown: Boolean) = run(session.setShown(shown))

    private fun run(commands: List<String>) { for (js in commands) webView?.evaluateJavascript(js, null) }

    fun openExternal(uri: Uri) {
        if (uri.scheme != "https" && uri.scheme != "http") return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    fun tearDown() {
        main.removeCallbacksAndMessages(null)
        webView?.removeJavascriptInterface("QuackbackBridge"); webView?.stopLoading(); webView?.destroy(); webView = null
        session = WidgetSession(config.locale); attachTo(null)
    }

    private inner class Bridge {
        // Called on a WebView background thread: hop to the main thread.
        @JavascriptInterface fun onEvent(json: String) {
            val p = JSBridge.parseEvent(json) ?: return
            main.post {
                if (p.event == QuackbackEvent.READY) run(session.ready())
                listener?.onEvent(p.event, p.data)
            }
        }
    }
}
