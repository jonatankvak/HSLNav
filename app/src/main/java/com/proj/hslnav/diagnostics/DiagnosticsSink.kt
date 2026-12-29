package com.proj.hslnav.diagnostics

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.data.privacy.DiagnosticsConsent

/** The service that receives diagnostics. Only [ConsentedDiagnostics] may use it. */
internal interface DiagnosticsSink {
    /** Starts sending. Crashes are reported from now on too. */
    fun start(consent: DiagnosticsConsent.Granted)

    /** Stops sending and deletes everything that still waits on the phone. */
    fun stop()

    /** Keeps proof of the player's consent next to the data it allows (GDPR Article 7). */
    fun recordConsent(consent: DiagnosticsConsent.Granted)

    fun log(event: DiagnosticEvent)

    fun report(failure: Throwable)
}
