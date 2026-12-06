package com.framebynavin.app.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One editor session. All script journal writes, save and discard use the same
 * mutex; a successfully closed session cannot recreate its journal.
 * Not a cross-process lock or a substitute for canonical revision checks.
 */
internal class ScriptEditorSession {
    private val mutex = Mutex()
    private var closed = false

    suspend fun journal(action: () -> Unit): Boolean = mutex.withLock {
        if (closed) false else { action(); true }
    }

    suspend fun <T> finish(action: suspend () -> T): T = mutex.withLock {
        check(!closed) { "This script editor has already closed." }
        val result = action()
        closed = true
        result
    }
}
