package com.quackback.sdk
import com.quackback.sdk.internal.JSBridge
import com.quackback.sdk.internal.WidgetSession
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WidgetSessionTest {
    private val identify = JSBridge.identifyCommand(ssoToken = "tok")
    private val openNewPost = JSBridge.openCommand(view = OpenView.NEW_POST, title = "T")
    private fun shown(b: Boolean) = JSBridge.shownCommand(b)

    @Test fun `nothing runs before ready`() {
        val s = WidgetSession("fr")
        assertEquals(emptyList<String>(), s.identify(identify))
        assertEquals(emptyList<String>(), s.updateMetadata(mapOf("plan" to "pro")))
        assertEquals(emptyList<String>(), s.open(openNewPost))
        assertEquals(emptyList<String>(), s.setShown(true))
    }

    @Test fun `ready sends identify, locale, metadata, open, then shown`() {
        val s = WidgetSession("fr")
        s.open(openNewPost); s.updateMetadata(mapOf("plan" to "pro")); s.identify(identify); s.setShown(true)
        assertEquals(listOf(
            identify,
            JSBridge.localeCommand("fr"),
            JSBridge.metadataCommand(mapOf("plan" to "pro")),
            openNewPost,
            shown(true),
        ), s.ready())
    }

    @Test fun `a preloaded hidden widget is told it is hidden`() {
        assertEquals(listOf(shown(false)), WidgetSession(null).ready())
    }

    @Test fun `metadata before ready is merged into one command`() {
        val s = WidgetSession(null)
        s.updateMetadata(mapOf("plan" to "pro", "stale" to "x"))
        s.updateMetadata(mapOf("team" to "core", "stale" to null))
        assertEquals(listOf(JSBridge.metadataCommand(mapOf("plan" to "pro", "team" to "core")), shown(false)), s.ready())
    }

    @Test fun `only the latest identify and open wait`() {
        val s = WidgetSession(null)
        s.identify(identify); s.identify(JSBridge.logoutCommand())
        s.open(JSBridge.openCommand()); s.open(openNewPost)
        assertEquals(listOf(JSBridge.logoutCommand(), openNewPost, shown(false)), s.ready())
    }

    @Test fun `after ready commands run immediately`() {
        val s = WidgetSession(null); s.ready()
        assertEquals(listOf(identify), s.identify(identify))
        assertEquals(listOf(JSBridge.metadataCommand(mapOf("a" to "1"))), s.updateMetadata(mapOf("a" to "1")))
        assertEquals(listOf(JSBridge.metadataCommand(mapOf("a" to "1", "b" to "2"))), s.updateMetadata(mapOf("b" to "2")))
        assertEquals(listOf(openNewPost), s.open(openNewPost))
        assertEquals(listOf(shown(true)), s.setShown(true))
    }

    @Test fun `reload resends state but not identify`() {
        val s = WidgetSession("de")
        s.identify(identify); s.updateMetadata(mapOf("plan" to "pro")); s.setShown(true); s.ready()
        s.pageWillLoad()
        assertFalse(s.isReady)
        assertEquals(emptyList<String>(), s.open(openNewPost))
        assertEquals(listOf(
            JSBridge.localeCommand("de"),
            JSBridge.metadataCommand(mapOf("plan" to "pro")),
            openNewPost,
            shown(true),
        ), s.ready())
    }
}
