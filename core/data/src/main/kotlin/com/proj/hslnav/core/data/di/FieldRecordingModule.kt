package com.proj.hslnav.core.data.di

import android.content.Context
import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.common.coroutines.IoDispatcher
import com.proj.hslnav.core.data.recording.DataStoreFieldRecordingSetting
import com.proj.hslnav.core.data.recording.FieldRecordingSetting
import com.proj.hslnav.core.data.recording.FieldRecordingStorage
import com.proj.hslnav.core.data.recording.createFieldRecorderStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.plus

@Module
@InstallIn(SingletonComponent::class)
internal object FieldRecordingModule {
    @Provides
    @Singleton
    fun provideFieldRecordingSetting(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): FieldRecordingSetting =
        DataStoreFieldRecordingSetting(createFieldRecorderStore(context, scope + ioDispatcher))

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
