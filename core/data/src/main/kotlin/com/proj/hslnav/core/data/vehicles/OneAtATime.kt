package com.proj.hslnav.core.data.vehicles

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/** Makes work for the same key wait, so the later one can use what the earlier one found. */
internal class OneAtATime<K> {
    private val running = MutableStateFlow(emptyMap<K, Any>())

    suspend fun <T> run(key: K, work: suspend () -> T): T {
        val claim = Any()
        while (running.updateAndGet { if (key in it) it else it + (key to claim) }[key] !== claim) {
            running.first { key !in it }
        }
        try {
            return work()
        } finally {
            running.update { it - key }
        }
    }
}
