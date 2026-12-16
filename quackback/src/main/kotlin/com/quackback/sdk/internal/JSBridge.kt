package com.quackback.sdk.internal
import com.quackback.sdk.OpenView
import com.quackback.sdk.QuackbackEvent
import org.json.JSONArray
import org.json.JSONObject

internal data class ParsedEvent(val event: QuackbackEvent, val data: Map<String, Any>)

internal object JSBridge {
    fun localeCommand(locale: String): String =
        "window.postMessage({type:'quackback:locale',data:${JSONObject.quote(locale)}},'*');"

    fun identifyCommand(ssoToken: String): String {
        val p = JSONObject().apply { put("ssoToken", ssoToken) }
        return "window.postMessage({type:'quackback:identify',data:$p},'*');"
    }
    fun identifyAnonymousCommand(): String {
        val p = JSONObject().apply { put("anonymous", true) }
        return "window.postMessage({type:'quackback:identify',data:$p},'*');"
    }
    fun openCommand(view: OpenView? = null, title: String? = null, board: String? = null): String {
        val p = JSONObject()
        view?.let { p.put("view", it.value) }
        title?.let { p.put("title", it) }
        board?.let { p.put("board", it) }
        if (p.length() == 0) return "window.postMessage({type:'quackback:open'},'*');"
        return "window.postMessage({type:'quackback:open',data:$p},'*');"
    }
    fun shownCommand(shown: Boolean) = "window.postMessage({type:'quackback:shown',data:$shown},'*');"
    fun logoutCommand() = "window.postMessage({type:'quackback:identify',data:null},'*');"

    /**
     * The widget replaces its whole metadata map with each message, so this
     * always carries the full, already merged map.
     */
    fun metadataCommand(metadata: Map<String, String>): String =
        "window.postMessage({type:'quackback:metadata',data:${JSONObject(metadata)}},'*');"

    /** Apply a metadata patch: a null value removes the key. */
    fun mergeMetadata(current: Map<String, String>, patch: Map<String, String?>): Map<String, String> {
        val next = current.toMutableMap()
        for ((k, v) in patch) if (v == null) next.remove(k) else next[k] = v
        return next
    }

    /**
     * Parse a message from the native bridge. The widget dispatches its message
     * type without the `quackback:` prefix, plus the full message. Widget events
     * arrive as `event` with `name` and `payload`; identify results arrive as
     * `identify-result`.
     */
    fun parseEvent(json: String): ParsedEvent? {
        return try {
            val obj = JSONObject(json)
            val message = obj.optJSONObject("data") ?: JSONObject()
            when (val name = obj.optString("event")) {
                "event" -> {
                    val event = QuackbackEvent.fromValue(message.optString("name")) ?: return null
                    ParsedEvent(event, toMap(message.optJSONObject("payload") ?: JSONObject()))
                }
                "identify-result" -> {
                    val success = message.optBoolean("success", false)
                    val user = message.optJSONObject("user")
                    val payload = mutableMapOf<String, Any>(
                        "success" to success,
                        "anonymous" to (success && user == null),
                    )
                    user?.let { payload["user"] = toMap(it) }
                    if (message.has("error") && !message.isNull("error")) payload["error"] = message.getString("error")
                    ParsedEvent(QuackbackEvent.IDENTIFY, payload)
                }
                "ready", "close", "navigate" -> {
                    val payload = toMap(message).toMutableMap().apply { remove("type") }
                    ParsedEvent(QuackbackEvent.fromValue(name)!!, payload)
                }
                else -> null
            }
        } catch (_: Exception) { null }
    }

    /** JSON object to a plain map; JSON nulls are left out. */
    fun toMap(obj: JSONObject): Map<String, Any> {
        val out = mutableMapOf<String, Any>()
        for (k in obj.keys()) toValue(obj.get(k))?.let { out[k] = it }
        return out
    }

    private fun toValue(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is JSONObject -> toMap(v)
        is JSONArray -> (0 until v.length()).map { toValue(v.get(it)) }
        else -> v
    }

    val bridgeScript = """
        (function(){
          var dispatch=function(e,d){var m=JSON.stringify({event:e,data:d});QuackbackBridge.onEvent(m);};
          window.__quackbackNative={dispatch:dispatch};
        })();
    """.trimIndent()
}
