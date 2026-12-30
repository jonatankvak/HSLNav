package com.proj.hslnav.core.common.coroutines

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform

/**
 * Screen state that keeps its last content while nobody watches, while it loads again, and when
 * loading fails.
 *
 * It loads while [state] is collected, and again after a [retry] or after being unwatched for longer
 * than the stop timeout. A failure ends the current load.
 *
 * @param initialValue shown until the first load delivers something.
 * @param errorState shown when loading fails before there is any content. Null keeps the current value.
 * @param stopTimeoutMillis how long loading goes on without a collector, such as during a rotation.
 * @param onFailure called for every failed load, also when the player does not see it.
 * @param load starts one load. It receives the last content, or null when there is none yet, and
 * everything it emits counts as content. Prefer `withContext` around slow work over `flowOn`, which can
 * lose content that was emitted right before a failure.
 */
class StickyContent<S>(
    scope: CoroutineScope,
    initialValue: S,
    private val errorState: S? = null,
    stopTimeoutMillis: Long = DEFAULT_STOP_TIMEOUT_MILLIS,
    private val onFailure: (Throwable) -> Unit,
    private val load: (lastContent: S?) -> Flow<S>,
) {
    private val retries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @Volatile
    private var hasContent = false

    @Volatile
    private var lastContent: S? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<S> = retries
        .onSubscription { emit(Unit) }
        .flatMapLatest { loadOnce() }
        // Remembers content where it is shown, so a load that was replaced early leaves no trace.
        .transform { result ->
            result.onSuccess { content ->
                lastContent = content
                hasContent = true
                emit(content)
            }.onFailure { error ->
                onFailure(error)
                if (!hasContent) errorState?.let { emit(it) }
            }
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis), initialValue)

    /** Loads again. Does nothing while [state] is not loading, because the next collector loads anyway. */
    fun retry() {
        retries.tryEmit(Unit)
    }

    private fun loadOnce(): Flow<Result<S>> = flow { emitAll(load(lastContent)) }
        .map { Result.success(it) }
        .catch { error -> emit(Result.failure(error)) }

    private companion object {
        const val DEFAULT_STOP_TIMEOUT_MILLIS = 5_000L
    }
}
