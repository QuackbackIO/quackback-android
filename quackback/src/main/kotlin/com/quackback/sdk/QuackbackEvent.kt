package com.quackback.sdk
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** Events the widget sends to the host app. [value] is the widget's own event name. */
enum class QuackbackEvent(val value: String) {
    /** The widget has loaded. */
    READY("ready"),
    /** The user closed the panel from inside the widget (the panel dismisses automatically). */
    CLOSE("close"),
    /** The widget asked to open an external link (`url`). The SDK opens it in the browser. */
    NAVIGATE("navigate"),
    /** The user voted or unvoted (`postId`, `voted`, `voteCount`). */
    VOTE("vote"),
    /** The user posted new feedback (`id`, `title`, `board`, `statusId`). */
    POST_CREATED("post:created"),
    /** The user commented on a post (`postId`, `commentId`, `parentId`). */
    COMMENT_CREATED("comment:created"),
    /** An anonymous user gave their email in the widget (`email`). */
    EMAIL_SUBMITTED("email-submitted"),
    /** The result of `identify` or `logout` (`success`, `user`, `anonymous`, `error`). */
    IDENTIFY("identify");
    companion object { fun fromValue(v: String) = entries.find { it.value == v } }
}

data class EventToken(val id: String = UUID.randomUUID().toString())
typealias EventListener = (Map<String, Any>) -> Unit

internal class EventEmitter {
    private data class Entry(val token: EventToken, val handler: EventListener)
    private val listeners = ConcurrentHashMap<QuackbackEvent, CopyOnWriteArrayList<Entry>>()
    fun on(event: QuackbackEvent, handler: EventListener): EventToken {
        val t = EventToken(); listeners.getOrPut(event) { CopyOnWriteArrayList() }.add(Entry(t, handler)); return t
    }
    fun off(token: EventToken) { for (l in listeners.values) l.removeIf { it.token == token } }
    fun emit(event: QuackbackEvent, data: Map<String, Any>) { listeners[event]?.forEach { it.handler(data) } }
    fun removeAll() { listeners.clear() }
}
