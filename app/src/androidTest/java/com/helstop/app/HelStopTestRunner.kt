package com.helstop.app

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import androidx.work.testing.WorkManagerTestInitHelper
import dagger.hilt.android.testing.CustomTestApplication
import java.io.File

class HelStopTestRunner : AndroidJUnitRunner() {
    override fun newApplication(
        classLoader: ClassLoader?,
        className: String?,
        context: Context?,
    ): Application = super.newApplication(
        classLoader,
        HelStopTestApplication_Application::class.java.name,
        context,
    )
}

/** Hilt generates the application that tests run in from this interface. */
@CustomTestApplication(TestDatabaseApplication::class)
interface HelStopTestApplication

/** Gives tests their own database files, so they never touch journeys saved in the debug app. */
open class TestDatabaseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Only HelStopApplication configures WorkManager. This one keeps its work in memory.
        WorkManagerTestInitHelper.initializeTestWorkManager(this)
    }

    override fun getDatabasePath(name: String): File = super.getDatabasePath("test-$name")
}
