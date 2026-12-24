package com.proj.hslnav.core.location

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Debug builds only: while a fix is set, [LocationRepository] reports it instead of the device's
 * location. Location permission and settings still apply.
 */
@Singleton
class FakeLocationOverride @Inject constructor() {
    private val _fix = MutableStateFlow<LocationState.Fix?>(null)
    val fix: StateFlow<LocationState.Fix?> = _fix.asStateFlow()

    fun set(fix: LocationState.Fix) {
        _fix.value = fix
    }

    fun clear() {
        _fix.value = null
    }
}
