package com.proj.hslnav.core.common.coroutines

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StickyContentTest {

    private val databaseError = IllegalStateException("database unavailable")
    private val reportedFailures = mutableListOf<Throwable>()
    private val lastContents = mutableListOf<String?>()
    private val loads get() = lastContents.size

    @Test
    fun loadsOnlyWhenWatched() = runTest {
        val content = stickyContent { emit("first") }
        runCurrent()
        assertEquals(0, loads)
        assertEquals(LOADING, content.state.value)

        watch(content)
        assertEquals(1, loads)
        assertEquals("first", content.state.value)
    }

    @Test
    fun followsEveryUpdateOfOneLoad() = runTest {
        val source = MutableStateFlow("first")
        val content = stickyContent { source.collect(this) }
        watch(content)

        source.value = "second"
        runCurrent()

        assertEquals("second", content.state.value)
        assertEquals(1, loads)
    }

    @Test
    fun failureBeforeAnyContent_showsTheErrorAndReportsIt() = runTest {
        val content = stickyContent { throw databaseError }
        watch(content)

        assertEquals(ERROR, content.state.value)
        assertEquals(listOf<Throwable>(databaseError), reportedFailures)
    }

    @Test
    fun failureBeforeAnyContent_keepsTheInitialValueWithoutAnErrorState() = runTest {
        val content = stickyContent(errorState = null) { throw databaseError }
        watch(content)

        assertEquals(LOADING, content.state.value)
        assertEquals(listOf<Throwable>(databaseError), reportedFailures)
    }

    @Test
    fun failureWhileCreatingTheFlow_isHandledLikeAnyOther() = runTest {
        val content = StickyContent<String>(
            scope = backgroundScope,
            initialValue = LOADING,
            errorState = ERROR,
            onFailure = reportedFailures::add,
            load = { throw databaseError },
        )
        watch(content)

        assertEquals(ERROR, content.state.value)
    }

    @Test
    fun failureAfterContent_keepsTheContentAndReportsIt() = runTest {
        val failure = CompletableDeferred<Nothing>()
        val content = stickyContent {
            emit("first")
            failure.await()
        }
        val shown = watch(content).shown

        failure.completeExceptionally(databaseError)
        runCurrent()

        assertEquals(listOf(LOADING, "first"), shown)
        assertEquals(1, reportedFailures.size)
    }

    @Test
    fun retryAfterAnError_keepsTheErrorUntilContentArrives() = runTest {
        val gate = CompletableDeferred<Unit>()
        val content = stickyContent { load ->
            if (load == 1) throw databaseError
            gate.await()
            emit("second")
        }
        watch(content)

        content.retry()
        runCurrent()
        assertEquals(2, loads)
        assertEquals(ERROR, content.state.value)

        gate.complete(Unit)
        runCurrent()
        assertEquals("second", content.state.value)
    }

    @Test
    fun failedRetries_neverReplaceContentAndCanBeRepeated() = runTest {
        val content = stickyContent { load ->
            if (load == 4) emit("recovered")
            if (load == 1) emit("first")
            throw databaseError
        }
        val shown = watch(content).shown

        repeat(3) {
            content.retry()
            runCurrent()
        }

        assertEquals(listOf(LOADING, "first", "recovered"), shown)
        assertEquals(4, reportedFailures.size)
    }

    @Test
    fun retryWhileLoading_cancelsTheLoadBeforeStartingAnother() = runTest {
        var active = 0
        var mostActive = 0
        val content = stickyContent { load ->
            active++
            mostActive = maxOf(mostActive, active)
            try {
                if (load == 2) emit("second")
                awaitCancellation()
            } finally {
                active--
            }
        }
        watch(content)

        content.retry()
        runCurrent()

        assertEquals("second", content.state.value)
        assertEquals(2, loads)
        assertEquals(1, mostActive)
        assertEquals(emptyList<Throwable>(), reportedFailures)
    }

    @Test
    fun returningWithinTheTimeout_keepsTheSameLoad() = runTest {
        val content = stickyContent {
            emit("first")
            awaitCancellation()
        }
        watch(content).job.cancel()
        advanceTimeBy(STOP_TIMEOUT_MILLIS - 1)
        runCurrent()
        watch(content)

        assertEquals(1, loads)
        assertEquals("first", content.state.value)
    }

    @Test
    fun returningWithinTheTimeoutAfterAnError_waitsForARetry() = runTest {
        val content = stickyContent { load ->
            if (load == 1) throw databaseError
            emit("second")
        }
        watch(content).job.cancel()
        advanceTimeBy(STOP_TIMEOUT_MILLIS - 1)
        runCurrent()
        watch(content)
        assertEquals(1, loads)
        assertEquals(ERROR, content.state.value)

        content.retry()
        runCurrent()
        assertEquals(2, loads)
        assertEquals("second", content.state.value)
    }

    @Test
    fun returningAfterTheTimeout_loadsAgainWhileShowingTheLastContent() = runTest {
        val gate = CompletableDeferred<Unit>()
        val content = stickyContent { load ->
            if (load == 1) {
                emit("first")
                awaitCancellation()
            }
            gate.await()
            emit("second")
        }
        leaveUntilStopped(watch(content))
        val shown = watch(content).shown
        assertEquals(2, loads)
        assertEquals(listOf("first"), shown)

        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("first", "second"), shown)
    }

    @Test
    fun failureAfterReturning_keepsTheContentFromBefore() = runTest {
        val content = stickyContent { load ->
            if (load > 1) throw databaseError
            emit("first")
            awaitCancellation()
        }
        leaveUntilStopped(watch(content))
        val shown = watch(content).shown

        assertEquals(1, reportedFailures.size)
        assertEquals(listOf("first"), shown)
    }

    @Test
    fun returningAfterAnError_loadsAgainWithoutARetry() = runTest {
        val content = stickyContent { load ->
            if (load == 1) throw databaseError
            emit("second")
        }
        leaveUntilStopped(watch(content))
        watch(content)

        assertEquals("second", content.state.value)
    }

    @Test
    fun retryWhileStopped_isNotRememberedForTheNextCollector() = runTest {
        val content = stickyContent {
            emit("first")
            awaitCancellation()
        }
        leaveUntilStopped(watch(content))

        content.retry()
        runCurrent()
        assertEquals(1, loads)

        watch(content)
        assertEquals(2, loads)
    }

    @Test
    fun everyLoadReceivesTheLastContentButNeverAnError() = runTest {
        val content = stickyContent { load ->
            if (load == 1) throw databaseError
            emit("content $load")
        }
        watch(content)
        repeat(2) {
            content.retry()
            runCurrent()
        }

        assertEquals(listOf(null, null, "content 2"), lastContents)
    }

    @Test
    fun supportsStatesWithoutAValue() = runTest {
        val source = MutableStateFlow<String?>(null)
        val content = StickyContent<String?>(
            scope = backgroundScope,
            initialValue = null,
            onFailure = reportedFailures::add,
            load = { source },
        )
        watch(content)
        assertNull(content.state.value)

        source.value = "first"
        runCurrent()
        assertEquals("first", content.state.value)
    }

    @Test
    fun failureAfterNullableContent_doesNotShowErrorState() = runTest {
        val failure = CompletableDeferred<Nothing>()
        val content = StickyContent<String?>(
            scope = backgroundScope,
            initialValue = LOADING,
            errorState = ERROR,
            onFailure = reportedFailures::add,
            load = {
                flow {
                    emit(null)
                    failure.await()
                }
            },
        )
        val shown = watch(content).shown

        failure.completeExceptionally(databaseError)
        runCurrent()

        assertEquals(listOf(LOADING, null), shown)
        assertEquals(1, reportedFailures.size)
    }

    /** [load] receives the number of the load, starting at 1. */
    private fun TestScope.stickyContent(
        errorState: String? = ERROR,
        load: suspend FlowCollector<String>.(Int) -> Unit,
    ) = StickyContent(
        scope = backgroundScope,
        initialValue = LOADING,
        errorState = errorState,
        stopTimeoutMillis = STOP_TIMEOUT_MILLIS,
        onFailure = reportedFailures::add,
        load = { lastContent ->
            lastContents += lastContent
            val number = loads
            flow { load(number) }
        },
    )

    private class Watcher<S>(val job: Job, val shown: List<S>)

    private fun <S> TestScope.watch(content: StickyContent<S>): Watcher<S> {
        val shown = mutableListOf<S>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            content.state.collect(shown::add)
        }
        runCurrent()
        return Watcher(job, shown)
    }

    private fun TestScope.leaveUntilStopped(watcher: Watcher<*>) {
        watcher.job.cancel()
        advanceTimeBy(STOP_TIMEOUT_MILLIS + 1)
        runCurrent()
    }

    private companion object {
        const val LOADING = "loading"
        const val ERROR = "error"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
