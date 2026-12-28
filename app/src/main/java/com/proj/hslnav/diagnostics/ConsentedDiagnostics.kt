package com.proj.hslnav.diagnostics

import com.proj.hslnav.core.common.coroutines.IoDispatcher
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.privacy.DiagnosticsConsent
import com.proj.hslnav.core.data.privacy.DiagnosticsConsentRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** Enough for everything that happens while the saved choice is still being read. */
private const val MAX_WAITING = 256

/** Passes diagnostics on only while the player agrees to it, and forgets them otherwise. */
@Singleton
internal class ConsentedDiagnostics @Inject constructor(
    private val sink: DiagnosticsSink,
    private val consents: DiagnosticsConsentRepository,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
) : Diagnostics {
    private val waiting = Channel<(DiagnosticsSink) -> Unit>(MAX_WAITING, BufferOverflow.DROP_OLDEST)

    override fun log(event: DiagnosticEvent) {
        waiting.trySend { it.log(event) }
    }

    override fun report(failure: Throwable) {
        waiting.trySend { it.report(failure) }
    }

    /** Runs as long as the app does. Until the choice is known, nothing is sent and nothing is lost. */
    suspend fun followConsent() = withContext(dispatcher) {
        var previous: DiagnosticsConsent? = null
        consents.consent.collectLatest { consent ->
            if (consent is DiagnosticsConsent.Granted) {
                sink.start(consent)
                val isNew = previous != null && previous !is DiagnosticsConsent.Granted
                previous = consent
                if (isNew) sink.recordConsent(consent)
                for (send in waiting) send(sink)
            } else {
                previous = consent
                sink.stop()
                // What happened without consent is never sent, even when the player agrees later.
                for (ignored in waiting) Unit
            }
        }
    }
}
