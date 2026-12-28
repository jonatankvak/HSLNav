package com.proj.hslnav.diagnostics

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The document is the record of what the app sends (GDPR Article 30). An event or attribute that it
 * does not explain must not be sent.
 */
class DiagnosticEventsAreDocumentedTest {
    private val events = listOf(
        DiagnosticEvent.AppStarted("CRASH"),
        DiagnosticEvent.AppVisibility(isVisible = true),
        DiagnosticEvent.JourneyStarted("id"),
        DiagnosticEvent.JourneyFinished("id", isAutomatic = true),
        DiagnosticEvent.LocationQuality("id", "AVAILABLE", "good"),
        DiagnosticEvent.RidesMatched("id", "TRACKING", emptyList(), emptyList(), 0, emptyList(), 0, 0, 0),
        DiagnosticEvent.JourneyConnection("id", isOffline = true),
        DiagnosticEvent.QuestionsAsked("id", 1),
        DiagnosticEvent.QuestionAnswered("id", isSure = true),
        DiagnosticEvent.JourneyEnded("id", 0, 0, emptyList()),
        DiagnosticEvent.VehicleFeed(isConnected = false, "TimeoutException"),
        DiagnosticEvent.TripLookupFailed("failed", "TimeoutException"),
        DiagnosticEvent.TransitDataProblem("nearby_transit", "failed", "TimeoutException"),
        DiagnosticEvent.ProblemMarked("id", "TRACKING"),
    )

    @Test
    fun everyEventIsListedHere() {
        val declared = DiagnosticEvent::class.java.declaredClasses
            .filter { DiagnosticEvent::class.java.isAssignableFrom(it) }
        assertEquals(declared.map { it.simpleName }.toSet(), events.map { it.javaClass.simpleName }.toSet())
    }

    @Test
    fun theDocumentListsEveryEventWithItsAttributes() {
        val documented = File("../docs/privacy/diagnostics.md").readLines()
            .dropWhile { it != "### App and journey events" }
            .takeWhile { !it.startsWith("### Crashes") }
            .filter { it.startsWith("| `") }
            .associate { row ->
                val cells = row.trim('|').split("|")
                cells[0].codes().single() to cells[1].codes().toSet()
            }
        assertEquals(events.associate { it.name to it.attributes.keys }, documented)
    }

    private fun String.codes() = Regex("`([^`]+)`").findAll(this).map { it.groupValues[1] }.toList()
}
