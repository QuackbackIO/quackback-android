package com.quackback.sdk
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.fragment.app.FragmentActivity
import com.quackback.sdk.internal.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * The Quackback widget. Every method can be called from any thread: the work
 * runs on the main thread, in the order the calls were made on each thread.
 * Listeners are called on the main thread.
 */
object Quackback {
    private var config: QuackbackConfig? = null
    private var appContext: Context? = null
    private var wvManager: QuackbackWebViewManager? = null
    private var launcher: LauncherButton? = null
    private var launcherWanted = false
    private var panel: PanelBottomSheet? = null
    private var openWhenResumed = false
    private val emitter = EventEmitter()
    private var currentActivity: Activity? = null
    private var serverTheme: ServerTheme? = null
    private val main = Handler(Looper.getMainLooper())

    private data class ServerTheme(val lightPrimary: String, val darkPrimary: String, val themeMode: String)

    private val lifecycle = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(a: Activity, s: Bundle?) { currentActivity = a }
        override fun onActivityStarted(a: Activity) { currentActivity = a }
        override fun onActivityResumed(a: Activity) {
            currentActivity = a
            if (launcherWanted && launcher?.activity !== a) installLauncher(a)
            if (openWhenResumed && a is FragmentActivity) { openWhenResumed = false; present(a) }
        }
        override fun onActivityPaused(a: Activity) {}
        override fun onActivityStopped(a: Activity) {}
        override fun onActivitySaveInstanceState(a: Activity, s: Bundle) {}
        override fun onActivityDestroyed(a: Activity) {
            if (launcher?.activity === a) { launcher?.remove(); launcher = null }
            if (currentActivity === a) currentActivity = null
        }
    }

    private val wvListener = object : WebViewEventListener {
        override fun onEvent(event: QuackbackEvent, data: Map<String, Any>) {
            if (event == QuackbackEvent.CLOSE) dismiss()
            if (event == QuackbackEvent.NAVIGATE) (data["url"] as? String)?.let { wvManager?.openExternal(Uri.parse(it)) }
            emitter.emit(event, data)
        }
        override fun onWebViewLost() { dismiss() }
    }

    fun configure(context: Context, config: QuackbackConfig, identity: Identity? = null) {
        val app = context.applicationContext
        onMain {
            this.config = config
            appContext = app
            (app as? Application)?.registerActivityLifecycleCallbacks(lifecycle)
            if (context is Activity) currentActivity = context
            fetchTheme(config.instanceUrl)
            if (identity != null) applyIdentity(identity)
        }
    }

    /** Start an anonymous session explicitly. */
    fun identify() { sendIdentify(JSBridge.identifyAnonymousCommand()) }

    /**
     * Identify the current user with a JWT signed by your backend with the
     * widget secret. Listen for [QuackbackEvent.IDENTIFY] to learn whether it
     * succeeded. The widget loads in the background right away, so the token
     * is used while it is fresh.
     */
    fun identify(ssoToken: String) { sendIdentify(JSBridge.identifyCommand(ssoToken = ssoToken)) }
    fun logout() { sendIdentify(JSBridge.logoutCommand()) }

    /**
     * Attach session metadata to feedback submitted through the widget.
     * Updates the keys passed and keeps the others; a `null` value removes a key.
     * Call after [configure].
     */
    fun metadata(patch: Map<String, String?>) { onMain { manager()?.updateMetadata(patch) } }

    private fun applyIdentity(identity: Identity) {
        when (identity) {
            is Identity.SsoToken -> identify(identity.token)
        }
    }

    private fun sendIdentify(command: String) {
        onMain { manager()?.let { it.loadIfNeeded(); it.identify(command) } }
    }

    /**
     * Open the panel. Called before an activity is showing (in `onCreate`, for
     * example), it opens once the activity resumes.
     */
    fun open(view: OpenView? = null, title: String? = null, board: String? = null) {
        onMain {
            val m = manager() ?: return@onMain
            m.open(JSBridge.openCommand(view, title, board))
            val act = currentActivity
            when {
                act != null && canShowPanel(act) -> present(act)
                // No activity yet (called in onCreate) or its state is saved: open on the next resume.
                act == null || act is FragmentActivity -> openWhenResumed = true
                // A plain Activity cannot host the panel.
            }
        }
    }

    fun close() { onMain { openWhenResumed = false; dismiss() } }

    /** Show the floating launcher button, on this activity and the ones after it. */
    fun showLauncher() {
        onMain {
            if (config == null) return@onMain
            launcherWanted = true
            currentActivity?.let { if (launcher?.activity !== it) installLauncher(it) }
        }
    }

    fun hideLauncher() { onMain { launcherWanted = false; launcher?.remove(); launcher = null } }
    fun on(event: QuackbackEvent, handler: EventListener) = emitter.on(event, handler)
    fun off(token: EventToken) { emitter.off(token) }

    fun destroy() {
        // Listeners go at once, so `on` calls made after `destroy` are kept.
        emitter.removeAll()
        onMain {
            dismiss(); launcherWanted = false; launcher?.remove(); launcher = null
            wvManager?.tearDown(); wvManager = null
            config = null; serverTheme = null; openWhenResumed = false
            (appContext as? Application)?.unregisterActivityLifecycleCallbacks(lifecycle)
            appContext = null; currentActivity = null
        }
    }

    // Internal: used by the panel fragment, which the system can recreate.
    internal fun webViewManager(): QuackbackWebViewManager? = wvManager
    internal fun panelCreated(sheet: PanelBottomSheet) {
        panel = sheet; launcher?.setOpen(true); wvManager?.setShown(true)
    }
    internal fun panelClosed(sheet: PanelBottomSheet) {
        if (panel !== sheet) return
        panel = null; launcher?.setOpen(false); wvManager?.setShown(false)
    }

    private fun onMain(work: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) work() else main.post(work)
    }

    private fun manager(): QuackbackWebViewManager? {
        val cfg = config ?: return null
        val app = appContext ?: return null
        return wvManager ?: QuackbackWebViewManager(cfg, app).also { it.listener = wvListener; wvManager = it }
    }

    private fun canShowPanel(act: Activity): Boolean {
        val fa = act as? FragmentActivity ?: return false
        return !fa.isFinishing && !fa.supportFragmentManager.isStateSaved
    }

    private fun present(act: Activity) {
        if (panel != null) return
        val fa = act as? FragmentActivity ?: return
        if (!canShowPanel(fa)) { openWhenResumed = true; return }
        manager() ?: return
        val sheet = PanelBottomSheet()
        sheet.show(fa.supportFragmentManager, "quackback")
        panel = sheet
    }

    private fun dismiss() {
        val p = panel ?: return
        if (p.isStateSaved) p.dismissAllowingStateLoss() else p.dismiss()
        panelClosed(p)
    }

    private fun installLauncher(act: Activity) {
        launcher?.remove()
        launcher = LauncherButton(act, config?.placement ?: QuackbackPosition.BOTTOM_RIGHT, resolveThemeColor(act)) {
            if (panel != null) close() else open()
        }.also { it.install(); it.setOpen(panel != null) }
    }

    private fun resolveThemeColor(act: Activity? = currentActivity): String? {
        val theme = serverTheme ?: return null
        val night = when (theme.themeMode) {
            "light" -> false
            "dark" -> true
            else -> act?.resources?.configuration?.uiMode?.and(Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        return if (night) theme.darkPrimary else theme.lightPrimary
    }

    private fun fetchTheme(instanceUrl: String) {
        Thread {
            try {
                val conn = URL("$instanceUrl/api/widget/config.json").openConnection() as HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                if (conn.responseCode == 200) {
                    val t = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONObject("theme")
                    if (t != null) {
                        val light = t.optString("lightPrimary", "#6366f1")
                        val theme = ServerTheme(
                            lightPrimary = light,
                            darkPrimary = t.optString("darkPrimary", light),
                            themeMode = t.optString("themeMode", "user"),
                        )
                        main.post {
                            if (config?.instanceUrl != instanceUrl) return@post // destroyed or reconfigured meanwhile
                            serverTheme = theme; launcher?.updateColor(resolveThemeColor())
                        }
                    }
                }
                conn.disconnect()
            } catch (_: Exception) {
                // Network error: the launcher keeps its default color
            }
        }.start()
    }
}
