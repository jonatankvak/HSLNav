package com.proj.hslnav.core.data.di

import android.content.Context
import com.proj.hslnav.core.data.recording.DataStoreFieldRecordingSetting
import com.proj.hslnav.core.data.recording.FieldRecordingSetting
import com.proj.hslnav.core.data.recording.FieldRecordingStorage
import com.proj.hslnav.core.data.recording.fieldRecorderStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object FieldRecordingModule {
    @Provides
    @Singleton
    fun provideFieldRecordingSetting(@ApplicationContext context: Context): FieldRecordingSetting =
        DataStoreFieldRecordingSetting(context.fieldRecorderStore)

    @Provides
    @Singleton
    fun provideFieldRecordingStorage(@ApplicationContext context: Context): FieldRecordingStorage =
        FieldRecordingStorage(
            resolveDirectory = {
                context.getExternalFilesDir(FieldRecordingStorage.DIRECTORY_NAME)
                    ?: File(context.filesDir, FieldRecordingStorage.DIRECTORY_NAME)
            },
        )
}
