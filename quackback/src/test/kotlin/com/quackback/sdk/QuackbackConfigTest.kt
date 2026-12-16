package com.quackback.sdk
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuackbackConfigTest {
    @Test fun `defaults`() {
        val c = QuackbackConfig(instanceUrl = "https://x.com")
        assertEquals(QuackbackPosition.BOTTOM_RIGHT, c.placement)
        assertNull(c.locale)
    }
    @Test fun `widget URL has native params`() {
        val c = QuackbackConfig(instanceUrl = "https://x.com")
        assertTrue(c.widgetURL.contains("source=native"))
        assertTrue(c.widgetURL.contains("platform=android"))
    }
    @Test fun `custom values preserved`() {
        val c = QuackbackConfig(
            instanceUrl = "https://fb.example.com",
            placement = QuackbackPosition.BOTTOM_LEFT,
            locale = "fr"
        )
        assertEquals(QuackbackPosition.BOTTOM_LEFT, c.placement)
        assertEquals("fr", c.locale)
    }
    @Test fun `widget URL carries locale`() {
        assertTrue(QuackbackConfig(instanceUrl = "https://x.com", locale = "fr").widgetURL.contains("locale=fr"))
    }
    @Test fun `widget URL contains path`() {
        val c = QuackbackConfig(instanceUrl = "https://custom.domain.com")
        assertTrue(c.widgetURL.contains("/widget"))
        assertTrue(c.widgetURL.contains("custom.domain.com"))
    }
}
