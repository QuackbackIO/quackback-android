package com.quackback.sdk
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import com.quackback.sdk.internal.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Quackback {
    private var config: QuackbackConfig? = null
    private var wvManager: QuackbackWebViewManager? = null
    private var launcher: LauncherButton? = null
    private var panel: PanelBottomSheet? = null
    private val emitter = EventEmitter()
    private var isShowing = false
    private var currentMetadata: Map<String, String> = emptyMap()
    private var currentActivity: Activity? = null
    private var serverTheme: ServerTheme? = null

    private data class ServerTheme(val lightPrimary: String, val darkPrimary: String)

    private val lifecycle = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(a: Activity) { currentActivity = a }
        override fun onActivityPaused(a: Activity) { if (currentActivity == a) currentActivity = null }
        override fun onActivityCreated(a: Activity, s: Bundle?) {}
        override fun onActivityStarted(a: Activity) {}
        override fun onActivityStopped(a: Activity) {}
        override fun onActivitySaveInstanceState(a: Activity, s: Bundle) {}
        override fun onActivityDestroyed(a: Activity) {}
    }

    private val wvListener = object : WebViewEventListener {
        override fun onEvent(event: QuackbackEvent, data: Map<String, Any>) {
            if (event == QuackbackEvent.CLOSE) close()
            if (event == QuackbackEvent.NAVIGATE) openExternal(data["url"] as? String)
            emitter.emit(event, data)
        }
    }

    fun configure(context: android.content.Context, config: QuackbackConfig, identity: Identity? = null) {
        this.config = config
        (context.applicationContext as? Application)?.registerActivityLifecycleCallbacks(lifecycle)
        fetchTheme(config.instanceUrl)
        if (identity != null) applyIdentity(identity)
    }

    /** Start an anonymous session explicitly. */
    fun identify() { enqueue(JSBridge.identifyAnonymousCommand()) }

    /**
     * Identify the current user with a JWT signed by your backend with the
     * widget secret. Listen for [QuackbackEvent.IDENTIFY] to learn whether it succeeded.
     */
    fun identify(ssoToken: String) { enqueue(JSBridge.identifyCommand(ssoToken = ssoToken)) }
    fun logout() { enqueue(JSBridge.logoutCommand()) }

    /**
     * Attach session metadata to feedback submitted through the widget.
     * Updates the keys passed and keeps the others; a `null` value removes a key.
     */
    fun metadata(patch: Map<String, String?>) {
        currentMetadata = JSBridge.mergeMetadata(currentMetadata, patch)
        enqueue(JSBridge.metadataCommand(currentMetadata))
    }

    private fun applyIdentity(identity: Identity) {
        when (identity) {
            is Identity.SsoToken -> identify(identity.token)
        }
    }

    fun open(view: OpenView? = null, title: String? = null, board: String? = null) {
        val cfg = config ?: return
        val act = currentActivity ?: return
        ensureWV(cfg); wvManager?.execute(JSBridge.openCommand(view, title, board)); present(act)
    }

    fun close() { dismiss() }

    fun showLauncher() {
        val cfg = config ?: return
        val act = currentActivity ?: return
        if (launcher != null) return
        val color = resolveThemeColor()
        launcher = LauncherButton(act, cfg.placement, color) { if (isShowing) close() else open() }.also { it.install() }
    }

    fun hideLauncher() { launcher?.remove(); launcher = null }
    fun on(event: QuackbackEvent, handler: EventListener) = emitter.on(event, handler)
    fun off(token: EventToken) { emitter.off(token) }

    fun destroy() {
        dismiss(); hideLauncher(); wvManager?.tearDown(); wvManager = null
        emitter.removeAll(); config = null; currentMetadata = emptyMap(); serverTheme = null
        (currentActivity?.applicationContext as? Application)?.unregisterActivityLifecycleCallbacks(lifecycle)
        currentActivity = null
    }

    private fun resolveThemeColor(): String? {
        val theme = serverTheme ?: return null
        val night = currentActivity?.resources?.configuration?.uiMode?.and(Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return if (night) theme.darkPrimary else theme.lightPrimary
    }

    private fun fetchTheme(instanceUrl: String) {
        Thread {
            try {
                val url = URL("$instanceUrl/api/widget/config.json")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                conn.requestMethod = "GET"
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().readText()
                    val json = JSONObject(body)
                    val t = json.optJSONObject("theme")
                    if (t != null) {
                        serverTheme = ServerTheme(
                            lightPrimary = t.optString("lightPrimary", "#6366f1"),
                            darkPrimary = t.optString("darkPrimary", t.optString("lightPrimary", "#6366f1")),
                        )
                        // Update launcher if already showing
                        currentActivity?.runOnUiThread {
                            launcher?.updateColor(resolveThemeColor())
                        }
                    }
                }
                conn.disconnect()
            } catch (_: Exception) {
                // Network error — use defaults
            }
        }.start()
    }

    private fun ensureWV(cfg: QuackbackConfig) { if (wvManager != null) return; wvManager = QuackbackWebViewManager(cfg).also { it.listener = wvListener } }
    /** Send a command to the widget. Commands wait, in order, until the widget is ready. */
    private fun enqueue(js: String) { val cfg = config ?: return; ensureWV(cfg); wvManager?.execute(js) }

    private fun openExternal(url: String?) {
        val uri = url?.let { Uri.parse(it) } ?: return
        if (uri.scheme != "https" && uri.scheme != "http") return
        val act = currentActivity ?: return
        try { act.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {}
    }

    private fun present(act: Activity) {
        if (isShowing) return; val m = wvManager ?: return; val fa = act as? FragmentActivity ?: return; m.loadIfNeeded(act)
        val sheet = PanelBottomSheet(m).also { it.onDismissed = { isShowing = false; launcher?.setOpen(false); panel = null } }
        sheet.show(fa.supportFragmentManager, "quackback"); isShowing = true; launcher?.setOpen(true); panel = sheet
    }

    private fun dismiss() { panel?.dismiss(); panel = null; isShowing = false; launcher?.setOpen(false) }
}
