package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.privacy.DiagnosticsConsentRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import com.proj.hslnav.core.testing.fakes.FakeDiagnosticsConsentRepository
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import com.proj.hslnav.core.testing.fakes.FakeModeStopCatalogRepository
import com.proj.hslnav.core.testing.fakes.FakeNearbyTransitRepository
import com.proj.hslnav.core.testing.fakes.FakeOngoingJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/** Builds Explore for one test, which passes only the repositories it is about. */
internal fun TestScope.createExploreViewModel(
    nearbyTransitRepository: NearbyTransitRepository = centralHelsinkiStopsRepository(),
    territoryRepository: TerritoryRepository = FakeTerritoryRepository(),
    progressionRepository: ProgressionRepository = FakeProgressionRepository(),
    modeStopCatalogRepository: ModeStopCatalogRepository = FakeModeStopCatalogRepository(),
    locationRepository: LocationRepository = FakeLocationRepository(),
    ongoingJourneyRepository: OngoingJourneyRepository = FakeOngoingJourneyRepository(),
    diagnostics: Diagnostics = FakeDiagnostics(),
    diagnosticsConsentRepository: DiagnosticsConsentRepository = FakeDiagnosticsConsentRepository(),
) = ExploreViewModel(
    nearbyTransitRepository = nearbyTransitRepository,
    territoryRepository = territoryRepository,
    progressionRepository = progressionRepository,
    modeStopCatalogRepository = modeStopCatalogRepository,
    locationRepository = locationRepository,
    dispatchers = testExploreDispatchers(),
    ongoingJourneyRepository = ongoingJourneyRepository,
    diagnostics = diagnostics,
    diagnosticsConsentRepository = diagnosticsConsentRepository,
)

internal fun TestScope.testExploreDispatchers(): ExploreDispatchers =
    StandardTestDispatcher(testScheduler).let { ExploreDispatchers(computation = it, io = it) }

/** Shows Explore until the test ends, and returns every state it showed. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.collectUiStates(viewModel: ExploreViewModel): MutableList<ExploreUiState> {
    val states = mutableListOf<ExploreUiState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect(states::add) }
    return states
}

internal fun centralHelsinkiStopsRepository() = FakeNearbyTransitRepository(
    defaultResponse = Result.success(NearbyTransitData(sampleCentralHelsinkiNearbyItems())),
)

internal fun fixAt(position: GeoPoint) =
    LocationState.Fix(position = position, accuracyMeters = 5f, timestampMillis = 1_000L)
