package com.proj.hslnav.di

import com.proj.hslnav.ongoing.AndroidOngoingJourneyPlatform
import com.proj.hslnav.ongoing.OngoingJourneyPlatform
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
