package com.proj.hslnav.core.common.diagnostics

/**
 * Tells the developer how the app behaves on a player's phone, so that problems can be found and
 * fixed (`docs/adr/0006-diagnostics-with-consent.md`).
 *
 * Nothing leaves the phone unless the player agreed. Callers do not have to check that. Every call
 * is safe on the main thread, returns at once and never throws.
 */
interface Diagnostics {
    fun log(event: DiagnosticEvent)

    /** Reports a failure the app survived but that should not have happened. */
    fun report(failure: Throwable)
}
