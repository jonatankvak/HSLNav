package com.proj.hslnav.diagnostics

import com.posthog.PostHogEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostHogRedactionTest {
    @Test
    fun onlyDeclaredEventsLeaveThePhone() {
        listOf("Application Opened", "\$screen", "\$identify", "\$feature_flag_called", "\$snapshot").forEach {
            assertNull(it, event(it).onlyDeclared())
        }
        assertEquals(CONSENT_EVENT, event(CONSENT_EVENT).onlyDeclared()?.event)
    }

    @Test
    fun onlyDeclaredPropertiesLeaveThePhone() {
        val sent = event(
            "\$exception",
            "\$device_model" to "Pixel",
            "\$network_carrier" to "Operator",
            "\$locale" to "fi",
            "\$timezone" to "Europe/Helsinki",
            "added_by_an_update" to "secret",
        ).onlyDeclared()

        assertEquals(mapOf<String, Any>("\$device_model" to "Pixel"), sent?.properties)
    }

    @Test
    fun messagesLosePlacesAndAddressesButStacksStayReadable() {
        val frame = mapOf("module" to "com.proj.hslnav.Explore", "function" to "load", "lineno" to 42)
        val sent = event(
            "\$exception",
            "\$exception_list" to listOf(
                mapOf(
                    "type" to "IllegalStateException",
                    "value" to "No stop HSL:1020453 near 60.169857, 24.938379 at https://api.example/x?token=abc",
                    "stacktrace" to mapOf("frames" to listOf(frame)),
                ),
            ),
        ).onlyDeclared()

        val exception = (sent?.properties?.get("\$exception_list") as List<*>).single() as Map<*, *>
        assertEquals("No stop [transit id] near [number], [number] at [url]", exception["value"])
        assertEquals("IllegalStateException", exception["type"])
        assertEquals(mapOf("frames" to listOf(frame)), exception["stacktrace"])
    }

    @Test
    fun messagesLoseKeysAndTokens() {
        val raw = """{"digitransit-subscription-key": "top-secret-999"} header=Bearer abc.def.ghi"""

        assertEquals(
            """{"digitransit-subscription-key=[REDACTED]"} header=Bearer [REDACTED]""",
            redactText(raw),
        )
    }

    private fun event(name: String, vararg properties: Pair<String, Any>) =
        PostHogEvent(event = name, distinctId = "id", properties = mutableMapOf(*properties))
}
