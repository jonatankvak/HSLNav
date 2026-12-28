package com.proj.hslnav.di

import com.proj.hslnav.core.data.privacy.DataController
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn

/** Tests never send diagnostics, so the app opens without asking, whatever `local.properties` says. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DataControllerModule::class])
object TestDataControllerModule {
    @Provides
    fun provideDataController(): DataController = DataController(name = "", email = "")
}
