package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FakeLocationRepository(
    initialState: LocationState = LocationState.Locating,
) : LocationRepository {
    private val stateFlow = MutableStateFlow(initialState)
    private val refreshCalls = MutableStateFlow(0)

    @Volatile
    var precisePermissionGranted: Boolean = true

    val refreshCallCount: Int
        get() = refreshCalls.value

    /** The real location updates only stop when nobody observes them. */
    val isObserved: Boolean
        get() = stateFlow.subscriptionCount.value > 0

    fun setState(state: LocationState) {
        stateFlow.value = state
    }

    override fun observeLocation(): Flow<LocationState> = stateFlow.asStateFlow()

    override fun refresh() = refreshCalls.update { it + 1 }

    override fun hasPrecisePermission(): Boolean = precisePermissionGranted
}
