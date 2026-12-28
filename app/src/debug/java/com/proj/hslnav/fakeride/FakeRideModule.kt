package com.proj.hslnav.fakeride

import android.util.Log
import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.location.FakeLocationOverride
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

@Module
@InstallIn(SingletonComponent::class)
internal object FakeRideModule {
    @Provides
    @Singleton
    fun provideFakeRideController(
        liveVehicles: LiveVehicleRepository,
        fakeLocation: FakeLocationOverride,
        @ApplicationScope scope: CoroutineScope,
    ): FakeRideController = FakeRideController(
        liveVehicles = liveVehicles,
        fakeLocation = fakeLocation,
        scope = scope,
        clockMillis = System::currentTimeMillis,
        log = { Log.i("FakeRide", it) },
    )
}
