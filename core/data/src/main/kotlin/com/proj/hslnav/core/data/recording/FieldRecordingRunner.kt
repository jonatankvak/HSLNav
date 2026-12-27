package com.proj.hslnav.core.data.recording

import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

private const val MAX_NEARBY_ACCURACY_METERS = 500f

/**
 * Connects live location diagnostics and foreground vehicle capture to [FieldRecorder] (`JON-66`).
 *
 * - Diagnostics from [LocationRepository.observeDiagnostics] are always forwarded while the app
 *   process is alive (so both foreground browsing and background Ongoing Journeys record every raw
 *   and rejected reading whenever field recording is enabled).
 * - While the app is open, [runWhileAppOpen] keeps location (once allowed) and the nearby vehicle
 *   feed active so every position is captured at full rate even without an Ongoing Journey.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class FieldRecordingRunner @Inject constructor(
    private val fieldRecorder: FieldRecorder,
    private val locationRepository: LocationRepository,
    private val liveVehicleRepository: LiveVehicleRepository,
    private val ongoingJourneyRepository: OngoingJourneyRepository,
) {
    private val processScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var diagnosticsStarted = false

    @Synchronized
    fun startLocationDiagnosticsBridge() {
        if (diagnosticsStarted) return
        diagnosticsStarted = true
        processScope.launch {
            locationRepository.observeDiagnostics().collect { event ->
                fieldRecorder.record(event.toRecordingEvent())
            }
        }
    }

    /**
     * Call inside a lifecycle-bound foreground scope (`onStart`..`onStop`) while the app is open.
     * Yields the vehicle feed while an Ongoing Journey is tracking so the app never opens two
     * simultaneous MQTT connections to HSL.
     */
    suspend fun runWhileAppOpen() {
        startLocationDiagnosticsBridge()
        combine(
            fieldRecorder.status,
            ongoingJourneyRepository.state,
        ) { status, ongoing ->
            val isRecording = status.isEnabled && status.isRecording
            val ongoingUsesFeed = ongoing is OngoingJourneyState.Loading ||
                ongoing.journeyOrNull?.phase == OngoingJourneyPhase.TRACKING ||
                ongoing.journeyOrNull?.phase == OngoingJourneyPhase.VERIFYING
            isRecording && !ongoingUsesFeed
        }
            .distinctUntilChanged()
            .flatMapLatest { shouldRunForegroundFeed ->
                if (shouldRunForegroundFeed) {
                    kotlinx.coroutines.flow.flow<Unit> {
                        keepLocationAndVehiclesRunning()
                    }
                } else {
                    emptyFlow()
                }
            }
            .collect {}
    }

    private suspend fun keepLocationAndVehiclesRunning() = coroutineScope {
        val positions = MutableSharedFlow<GeoPoint>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        launch {
            locationRepository.observeLocation().collect { state ->
                if (state is LocationState.Fix && state.accuracyMeters <= MAX_NEARBY_ACCURACY_METERS) {
                    positions.emit(state.position)
                }
            }
        }
        launch {
            liveVehicleRepository.observeNearbyVehicles(positions).collect {}
        }
    }
}
