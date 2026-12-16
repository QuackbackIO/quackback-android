package com.quackback.sdk
import com.quackback.sdk.internal.JSBridge
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class JSBridgeTest {
    // Commands

    @Test fun `identify SSO`() {
        assertEquals("""window.postMessage({type:'quackback:identify',data:{"ssoToken":"t"}},'*');""", JSBridge.identifyCommand(ssoToken = "t"))
    }
    @Test fun `identify anonymous`() {
        assertEquals("""window.postMessage({type:'quackback:identify',data:{"anonymous":true}},'*');""", JSBridge.identifyAnonymousCommand())
    }
    @Test fun `logout`() { assertEquals("window.postMessage({type:'quackback:identify',data:null},'*');", JSBridge.logoutCommand()) }
    @Test fun `locale is escaped`() {
        assertEquals("""window.postMessage({type:'quackback:locale',data:"fr"},'*');""", JSBridge.localeCommand("fr"))
        assertTrue(JSBridge.localeCommand("fr\"},'*');alert(1);//").contains("data:\"fr\\\"},"))
    }
    @Test fun `open empty`() {
        assertEquals("window.postMessage({type:'quackback:open'},'*');", JSBridge.openCommand())
    }
    @Test fun `open new post`() {
        val js = JSBridge.openCommand(view = OpenView.NEW_POST, title = "Crash", board = "bugs")
        assertTrue(js.startsWith("window.postMessage({type:'quackback:open',data:{"))
        assertTrue(js.contains("\"view\":\"new-post\""))
        assertTrue(js.contains("\"title\":\"Crash\""))
        assertTrue(js.contains("\"board\":\"bugs\""))
    }

    // Metadata

    @Test fun `metadata command carries full map`() {
        val js = JSBridge.metadataCommand(mapOf("plan" to "pro"))
        assertEquals("""window.postMessage({type:'quackback:metadata',data:{"plan":"pro"}},'*');""", js)
    }
    @Test fun `merge keeps earlier keys`() {
        val a = JSBridge.mergeMetadata(emptyMap(), mapOf("plan" to "pro"))
        assertEquals(mapOf("plan" to "pro", "team" to "core"), JSBridge.mergeMetadata(a, mapOf("team" to "core")))
    }
    @Test fun `merge null removes key`() {
        assertEquals(mapOf("team" to "core"), JSBridge.mergeMetadata(mapOf("plan" to "pro", "team" to "core"), mapOf("plan" to null)))
    }

    // Parsing (fixtures are what the widget dispatches today)

    @Test fun `parse vote`() {
        val p = JSBridge.parseEvent("""{"event":"event","data":{"type":"quackback:event","name":"vote","payload":{"postId":"p1","voted":true,"voteCount":333}}}""")!!
        assertEquals(QuackbackEvent.VOTE, p.event)
        assertEquals("p1", p.data["postId"]); assertEquals(true, p.data["voted"]); assertEquals(333, p.data["voteCount"])
    }
    @Test fun `parse post created with nested board`() {
        val p = JSBridge.parseEvent("""{"event":"event","data":{"type":"quackback:event","name":"post:created","payload":{"id":"post_1","title":"Dark mode","board":{"slug":"ideas"},"statusId":null}}}""")!!
        assertEquals(QuackbackEvent.POST_CREATED, p.event)
        assertEquals("Dark mode", p.data["title"])
        assertEquals("ideas", (p.data["board"] as Map<*, *>)["slug"])
        assertFalse(p.data.containsKey("statusId"))
    }
    @Test fun `parse comment created`() {
        val p = JSBridge.parseEvent("""{"event":"event","data":{"type":"quackback:event","name":"comment:created","payload":{"postId":"p","commentId":"c","parentId":null}}}""")!!
        assertEquals(QuackbackEvent.COMMENT_CREATED, p.event)
    }
    @Test fun `parse email submitted`() {
        val p = JSBridge.parseEvent("""{"event":"event","data":{"type":"quackback:event","name":"email-submitted","payload":{"email":"a@b.c"}}}""")!!
        assertEquals(QuackbackEvent.EMAIL_SUBMITTED, p.event); assertEquals("a@b.c", p.data["email"])
    }
    @Test fun `unknown widget event is dropped`() {
        assertNull(JSBridge.parseEvent("""{"event":"event","data":{"type":"quackback:event","name":"something-new","payload":{}}}"""))
    }
    @Test fun `parse identify success`() {
        val p = JSBridge.parseEvent("""{"event":"identify-result","data":{"type":"quackback:identify-result","success":true,"user":{"id":"u","email":"a@b.c"}}}""")!!
        assertEquals(QuackbackEvent.IDENTIFY, p.event)
        assertEquals(true, p.data["success"]); assertEquals(false, p.data["anonymous"])
        assertEquals("a@b.c", (p.data["user"] as Map<*, *>)["email"])
    }
    @Test fun `parse identify failure`() {
        val p = JSBridge.parseEvent("""{"event":"identify-result","data":{"type":"quackback:identify-result","success":false,"error":"TOKEN_INVALID"}}""")!!
        assertEquals(false, p.data["success"]); assertEquals("TOKEN_INVALID", p.data["error"]); assertNull(p.data["user"])
    }
    @Test fun `parse identify anonymous or logout`() {
        val p = JSBridge.parseEvent("""{"event":"identify-result","data":{"type":"quackback:identify-result","success":true,"user":null}}""")!!
        assertEquals(true, p.data["anonymous"])
    }
    @Test fun `parse ready and close`() {
        assertEquals(QuackbackEvent.READY, JSBridge.parseEvent("""{"event":"ready","data":{"type":"quackback:ready"}}""")!!.event)
        assertEquals(QuackbackEvent.CLOSE, JSBridge.parseEvent("""{"event":"close","data":{"type":"quackback:close"}}""")!!.event)
    }
    @Test fun `parse navigate carries url`() {
        val p = JSBridge.parseEvent("""{"event":"navigate","data":{"type":"quackback:navigate","url":"https://x.com/b/p"}}""")!!
        assertEquals(QuackbackEvent.NAVIGATE, p.event); assertEquals("https://x.com/b/p", p.data["url"]); assertNull(p.data["type"])
    }
    @Test fun `ignores other widget messages`() {
        for (name in listOf("unread", "expand", "auth-change", "vote", "submit")) {
            assertNull(name, JSBridge.parseEvent("""{"event":"$name","data":{"type":"quackback:$name"}}"""))
        }
    }
    @Test fun `nulls inside arrays keep their place`() {
        val p = JSBridge.parseEvent("""{"event":"event","data":{"type":"quackback:event","name":"vote","payload":{"list":[1,null,3]}}}""")!!
        assertEquals(listOf(1, null, 3), p.data["list"])
    }
    @Test fun `shown command`() {
        assertEquals("window.postMessage({type:'quackback:shown',data:true},'*');", JSBridge.shownCommand(true))
    }
    @Test fun `parse invalid`() {
        assertNull(JSBridge.parseEvent("bad")); assertNull(JSBridge.parseEvent("")); assertNull(JSBridge.parseEvent("{}"))
    }
    @Test fun `bridge script contains native bridge setup`() {
        assertTrue(JSBridge.bridgeScript.contains("__quackbackNative"))
        assertTrue(JSBridge.bridgeScript.contains("QuackbackBridge.onEvent(m)"))
        assertTrue(JSBridge.bridgeScript.contains("JSON.stringify({event:e,data:d})"))
    }
}
