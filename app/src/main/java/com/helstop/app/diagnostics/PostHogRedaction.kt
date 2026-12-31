package com.helstop.app.diagnostics

import com.posthog.PostHogEvent

internal const val CONSENT_EVENT = "diagnostics_consent_given"
internal const val CONSENT_NOTICE_VERSION = "consent_notice_version"
internal const val CONSENT_GIVEN_AT = "consent_given_at"

/**
 * PostHog adds more on its own, such as the phone operator, language and time zone. Only what the
 * privacy notice names may leave the phone, so everything that is not listed here is removed.
 */
private val DECLARED_PROPERTIES = setOf(
    "\$app_version",
    "\$app_build",
    "\$app_namespace",
    "\$device_manufacturer",
    "\$device_model",
    "\$is_emulator",
    "\$os_name",
    "\$os_version",
    "\$session_id",
    "\$lib",
    "\$lib_version",
    "\$geoip_disable",
    "\$process_person_profile",
    "\$exception_list",
    "\$exception_level",
    CONSENT_NOTICE_VERSION,
    CONSENT_GIVEN_AT,
)

private val DECLARED_EVENTS = setOf("\$exception", CONSENT_EVENT)

private const val MAX_TEXT_LENGTH = 500

private val API_KEY = Regex(
    """(digitransit-subscription-key|subscription-key|api[_-]?key|token)["']?\s*[:=]\s*["']?[^\s&;,"']+""",
    RegexOption.IGNORE_CASE,
)

private val BEARER = Regex("""Bearer\s+\S+""", RegexOption.IGNORE_CASE)

private val URL = Regex("""\b[a-z][a-z0-9+.-]*://\S+""", RegexOption.IGNORE_CASE)

/** Three or more decimals place a coordinate within about 100 meters. */
private val PRECISE_NUMBER = Regex("""-?\d+[.,]\d{3,}""")

/** Stops, routes and trips, such as `HSL:1020453`. */
private val TRANSIT_ID = Regex("""\bHSL[a-z]*:[\w:.-]+""", RegexOption.IGNORE_CASE)

/** Null when the notice does not cover the event at all. */
internal fun PostHogEvent.onlyDeclared(): PostHogEvent? {
    if (event !in DECLARED_EVENTS) return null
    val declared = properties.orEmpty()
        .filterKeys { it in DECLARED_PROPERTIES }
        .mapValues { (key, value) -> if (key == "\$exception_list") redacted(value) else value }
    return copy(properties = declared.toMutableMap())
}

/** An exception message can repeat what the app was working on, such as a location or a web address. */
internal fun redactText(text: String): String = text
    .replace(API_KEY, "$1=[REDACTED]")
    .replace(BEARER, "Bearer [REDACTED]")
    .replace(URL, "[url]")
    .replace(TRANSIT_ID, "[transit id]")
    .replace(PRECISE_NUMBER, "[number]")
    .take(MAX_TEXT_LENGTH)

/** Only the messages: class and method names have to stay readable. */
private fun redacted(value: Any, key: String? = null): Any = when {
    value is String && key == "value" -> redactText(value)
    value is Map<*, *> ->
        value.entries
            .mapNotNull { (name, inner) -> inner?.let { name.toString() to redacted(it, name.toString()) } }
            .toMap()
    value is List<*> -> value.mapNotNull { inner -> inner?.let { redacted(it) } }
    else -> value
}
