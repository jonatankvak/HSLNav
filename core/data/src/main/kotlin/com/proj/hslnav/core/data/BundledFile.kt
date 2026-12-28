package com.proj.hslnav.core.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * A file shipped inside the app. It is read and parsed once, on [dispatcher], the first time it is
 * needed, so callers may ask for it from the main thread.
 */
internal class BundledFile<T : Any>(
    private val path: String,
    private val dispatcher: CoroutineDispatcher,
    private val parse: (String) -> T,
) {
    private val lock = Mutex()

    @Volatile
    private var content: T? = null

    suspend fun get(): T = content ?: lock.withLock {
        content ?: withContext(dispatcher) { parse(readText()) }.also { content = it }
    }

    private fun readText(): String {
        val stream = requireNotNull(BundledFile::class.java.classLoader?.getResourceAsStream(path)) {
            "Bundled file not found at '$path'."
        }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}
