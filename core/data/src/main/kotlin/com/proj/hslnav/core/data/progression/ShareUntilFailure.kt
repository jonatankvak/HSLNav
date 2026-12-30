package com.proj.hslnav.core.data.progression

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn

/**
 * Collects this flow once for everyone, from the first collector until [scope] ends. Later
 * collectors start with the latest value.
 *
 * A failure reaches every collector instead of [scope], where it would crash the app. The next
 * collector after a failure starts over.
 */
internal fun <T> Flow<T>.shareUntilFailure(scope: CoroutineScope): Flow<T> {
    val upstream = map { Result.success(it) }.catch { error -> emit(Result.failure(error)) }
    val lock = Any()
    var current: SharedFlow<Result<T>>? = null

    fun currentOrRestarted(): SharedFlow<Result<T>> = synchronized(lock) {
        current?.takeUnless { it.replayCache.lastOrNull()?.isFailure == true }
            // Lazily, because WhileSubscribed would keep a coroutine for every failed attempt.
            ?: upstream.shareIn(scope, SharingStarted.Lazily, replay = 1).also { current = it }
    }

    return flow { emitAll(currentOrRestarted().map { it.getOrThrow() }) }
}
