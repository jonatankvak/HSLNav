package com.proj.hslnav

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import androidx.work.testing.WorkManagerTestInitHelper
import dagger.hilt.android.testing.CustomTestApplication
import java.io.File

class HslNavTestRunner : AndroidJUnitRunner() {
    override fun newApplication(
        classLoader: ClassLoader?,
        className: String?,
        context: Context?,
    ): Application = super.newApplication(
        classLoader,
        HslNavTestApplication_Application::class.java.name,
        context,
    )
}

/** Hilt generates the application that tests run in from this interface. */
@CustomTestApplication(TestDatabaseApplication::class)
interface HslNavTestApplication

/** Gives tests their own database files, so they never touch journeys saved in the debug app. */
open class TestDatabaseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Only HslNavApplication configures WorkManager. This one keeps its work in memory.
        WorkManagerTestInitHelper.initializeTestWorkManager(this)
    }

    override fun getDatabasePath(name: String): File = super.getDatabasePath("test-$name")
}
