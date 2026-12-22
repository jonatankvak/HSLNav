package com.proj.hslnav.di

import com.proj.hslnav.BuildConfig
import com.proj.hslnav.core.database.di.DatabaseAllowDestructiveMigration
import com.proj.hslnav.core.network.di.DigitransitApiKey
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @DigitransitApiKey
    fun provideDigitransitApiKey(): String = BuildConfig.DIGITRANSIT_API_KEY

    @Provides
    @DatabaseAllowDestructiveMigration
    fun provideDatabaseAllowDestructiveMigration(): Boolean = BuildConfig.DEBUG
}
