package com.helstop.app.ongoing

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchFromReceiverTest {
    @Test
    fun slowWorkContinuesAfterTheReceiverRanOutOfTime() = runTest {
        var receiverDoneAt: Long? = null
        var isWorkDone = false
        backgroundScope.launchFromReceiver(onReceiverDone = { receiverDoneAt = currentTime }) {
            delay(20_000)
            isWorkDone = true
        }

        advanceTimeBy(MAX_RECEIVER_MILLIS)
        runCurrent()
        assertEquals(MAX_RECEIVER_MILLIS, receiverDoneAt)
        assertFalse(isWorkDone)

        advanceTimeBy(20_000)
        runCurrent()
        assertTrue(isWorkDone)
    }

    @Test
    fun receiverIsDoneAsSoonAsTheWorkIs() = runTest {
        var receiverDoneAt: Long? = null
        backgroundScope.launchFromReceiver(onReceiverDone = { receiverDoneAt = currentTime }) { delay(100) }

        advanceTimeBy(MAX_RECEIVER_MILLIS * 2)
        assertEquals(100L, receiverDoneAt)
    }
}
