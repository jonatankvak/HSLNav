package com.helstop.app.di

import com.helstop.app.ongoing.AndroidOngoingJourneyPlatform
import com.helstop.app.ongoing.OngoingJourneyPlatform
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class OngoingJourneyModule {
    @Binds
    abstract fun bindOngoingJourneyPlatform(
        implementation: AndroidOngoingJourneyPlatform,
    ): OngoingJourneyPlatform
}
