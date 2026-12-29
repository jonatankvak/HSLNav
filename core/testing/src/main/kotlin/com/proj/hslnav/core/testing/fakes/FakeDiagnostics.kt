package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics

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
