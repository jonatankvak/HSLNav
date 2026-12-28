package com.proj.hslnav.core.data

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BundledFileTest {

    @Test
    fun isReadOnTheGivenDispatcherAndOnlyOnce() = runTest {
        val background = PausedDispatcher()
        var reads = 0
        val file = BundledFile("territories/helsinki_territories.geojson", background) {
            reads++
            it
        }

        val callers = List(2) { async { file.get() } }
        runCurrent()
        assertEquals("Nothing may be read on the caller's thread", 0, reads)

        background.runAll()
        assertTrue(callers.awaitAll().all { it.isNotBlank() })
        file.get()
        assertEquals(1, reads)
    }

    /** Holds back everything dispatched to it until [runAll]. */
    private class PausedDispatcher : CoroutineDispatcher() {
        private val waiting = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            waiting += block
        }

        fun runAll() {
            while (waiting.isNotEmpty()) waiting.removeFirst().run()
        }
    }
}
