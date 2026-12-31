package com.helstop.app.fakeride

import android.util.Log
import com.helstop.core.common.coroutines.ApplicationScope
import com.helstop.core.data.vehicles.LiveVehicleRepository
import com.helstop.core.location.FakeLocationOverride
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
