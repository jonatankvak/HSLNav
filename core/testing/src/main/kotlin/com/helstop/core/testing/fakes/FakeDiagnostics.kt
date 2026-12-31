package com.helstop.core.testing.fakes

import com.helstop.core.common.diagnostics.DiagnosticEvent
import com.helstop.core.common.diagnostics.Diagnostics

class FakeDiagnostics : Diagnostics {
    val events: MutableList<DiagnosticEvent> = mutableListOf()
    val failures: MutableList<Throwable> = mutableListOf()

    override fun log(event: DiagnosticEvent) {
        events += event
    }

    override fun report(failure: Throwable) {
        failures += failure
    }
}
