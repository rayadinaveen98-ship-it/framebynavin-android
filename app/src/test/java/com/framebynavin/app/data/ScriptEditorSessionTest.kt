package com.framebynavin.app.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScriptEditorSessionTest {
    @Test fun successfulFinishPreventsLateJournalWrites() = runTest {
        val session = ScriptEditorSession()
        val events = mutableListOf<String>()
        assertTrue(session.journal { events += "journal" })
        session.finish { events += "commit" }
        assertFalse(session.journal { events += "late" })
        assertEquals(listOf("journal", "commit"), events)
    }

    @Test fun failedFinishLeavesSessionOpenForRetry() = runTest {
        val session = ScriptEditorSession()
        val failure = runCatching { session.finish { error("Save failed") } }
        assertTrue(failure.isFailure)
        assertTrue(session.journal { })
        assertEquals("saved", session.finish { "saved" })
        assertFalse(session.journal { })
    }

    @Test fun queuedJournalCannotRecreateDiscardedDraft() = runTest {
        val session = ScriptEditorSession()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val finish = async {
            session.finish {
                entered.complete(Unit)
                release.await()
                "discarded"
            }
        }
        entered.await()
        var journalRan = false
        val late = async { session.journal { journalRan = true } }
        runCurrent()
        assertFalse(late.isCompleted)
        release.complete(Unit)
        assertEquals("discarded", finish.await())
        assertFalse(late.await())
        assertFalse(journalRan)
    }

    @Test fun independentSessionDoesNotInheritClosedState() = runTest {
        val first = ScriptEditorSession()
        first.finish { }
        val second = ScriptEditorSession()
        assertFalse(first.journal { })
        assertTrue(second.journal { })
    }
}
