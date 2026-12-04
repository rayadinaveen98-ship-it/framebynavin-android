package com.framebynavin.app.cloud

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Serializes account operations across manager instances and rejects work queued before a switch. */
internal class CloudAccountChanged : IllegalStateException(
    "Account changed. The older operation was cancelled. Please retry."
)

/** Non-secret identity of queued work. Refreshing a token does not change
 * the generation; signing out or signing in again does. */
internal data class CloudWorkIdentity(val userId: String, val generation: Long) {
    init {
        require(userId.isNotBlank() && generation >= 0)
    }
    fun requireMatches(current: CloudWorkIdentity?) {
        if (this != current) throw CloudAccountChanged()
    }
}

internal class CloudAccountGate {
    private val mutex = Mutex()
    private val transitions = java.util.concurrent.atomic.AtomicInteger(0)

    fun transitionPending(): Boolean = transitions.get() > 0

    suspend fun <T> current(generation: () -> Long, block: suspend (Long) -> T): T {
        val expected = generation()
        return mutex.withLock {
            requireCurrent(expected, generation())
            block(expected)
        }
    }

    /** Invalidate queued requests immediately, then wait for an in-flight operation to finish. */
    suspend fun <T> transition(
        invalidate: () -> Long,
        generation: () -> Long,
        block: suspend (Long) -> T,
    ): T {
        transitions.incrementAndGet()
        try {
            val expected = invalidate()
            return mutex.withLock {
                requireCurrent(expected, generation())
                block(expected)
            }
        } finally {
            transitions.decrementAndGet()
        }
    }

    fun requireCurrent(expected: Long, actual: Long) {
        if (expected != actual) throw CloudAccountChanged()
    }
}
