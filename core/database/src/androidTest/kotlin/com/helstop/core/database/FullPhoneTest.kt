package com.helstop.core.database

import android.content.Context
import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.helstop.core.database.internal.HelStopRoomDatabase
import com.helstop.core.database.ongoing.RoomOngoingJourneyStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The app tells the player that the phone is full by the type of this exception, so Android has to throw it. */
@RunWith(AndroidJUnit4::class)
class FullPhoneTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        HelStopRoomDatabase::class.java,
    ).build()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun savingAJourneyWithoutSpaceLeftSaysThatThePhoneIsFull() = runTest {
        val store = RoomOngoingJourneyStore(database.ongoingJourneyDao(), database.ongoingJourneyLogDao())
        store.create("first", startedAtEpochMillis = 1_000L)
        // No larger than it already is.
        database.openHelper.writableDatabase.setMaximumSize(1L)

        val tooLong = "x".repeat(100_000)
        val failure = runCatching { store.create(tooLong, startedAtEpochMillis = 2_000L) }.exceptionOrNull()

        assertTrue("$failure", failure is SQLiteFullException)
    }
}
