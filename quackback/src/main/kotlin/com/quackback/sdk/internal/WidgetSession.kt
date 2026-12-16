package com.quackback.sdk.internal

/**
 * What the SDK has to tell the widget, and when.
 *
 * Mirrors the web SDK: an identify (or logout) waits until the widget is
 * ready and is sent once, since the widget keeps its own session across
 * reloads. Locale, metadata and whether the panel is shown are state, sent
 * again on every `ready`, so a reloaded page gets them back. Only the latest
 * `open` waits. Each method returns the commands to run now, in order.
 */
internal class WidgetSession(private val locale: String?) {
    var metadata: Map<String, String> = emptyMap(); private set
    var isReady = false; private set
    private var shown = false
    private var pendingIdentify: String? = null
    private var pendingOpen: String? = null

    fun identify(command: String): List<String> {
        if (isReady) return listOf(command)
        pendingIdentify = command; return emptyList()
    }

    fun updateMetadata(patch: Map<String, String?>): List<String> {
        metadata = JSBridge.mergeMetadata(metadata, patch)
        return if (isReady) listOf(JSBridge.metadataCommand(metadata)) else emptyList()
    }

    fun open(command: String): List<String> {
        if (isReady) return listOf(command)
        pendingOpen = command; return emptyList()
    }

    /** Whether the host shows the panel; a hidden widget leaves new replies unread. */
    fun setShown(value: Boolean): List<String> {
        shown = value
        return if (isReady) listOf(JSBridge.shownCommand(value)) else emptyList()
    }

    /** The widget sent `ready`. */
    fun ready(): List<String> {
        isReady = true
        val commands = mutableListOf<String>()
        pendingIdentify?.let { commands.add(it); pendingIdentify = null }
        locale?.let { commands.add(JSBridge.localeCommand(it)) }
        if (metadata.isNotEmpty()) commands.add(JSBridge.metadataCommand(metadata))
        pendingOpen?.let { commands.add(it); pendingOpen = null }
        // After the open, as the web SDK does, so the opened view counts as seen.
        commands.add(JSBridge.shownCommand(shown))
        return commands
    }

    /** The page is (re)loading: hold commands until the next `ready`. */
    fun pageWillLoad() { isReady = false }
}
