package io.github.alokdebnath.parlo.core.data.repository

import app.cash.turbine.test
import io.github.alokdebnath.parlo.core.data.archive.DeleteResult
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeferredDeletesTest {
    private val window = 10.seconds
    private val deleted = mutableListOf<Long>()
    private val results = mutableMapOf<Long, DeleteResult>()

    private fun TestScope.deletes() = DeferredDeletes(
        scope = backgroundScope,
        delete = { id -> (results[id] ?: DeleteResult.Deleted).also { if (it == DeleteResult.Deleted) deleted += id } },
        window = window,
    )

    @Test
    fun `hides at once and deletes when the window closes`() = runTest {
        val deletes = deletes()
        deletes.schedule(listOf(1, 2))
        assertEquals(setOf(1L, 2L), deletes.hidden.value)
        advanceTimeBy(window - 1.seconds)
        runCurrent()
        assertEquals(emptyList<Long>(), deleted)
        advanceTimeBy(2.seconds)
        runCurrent()
        assertEquals(listOf(1L, 2L), deleted)
        assertEquals(emptySet<Long>(), deletes.hidden.value)
    }

    @Test
    fun `undo inside the window brings the items back and deletes nothing`() = runTest {
        val deletes = deletes()
        deletes.schedule(listOf(1))
        deletes.undo()
        assertEquals(emptySet<Long>(), deletes.hidden.value)
        advanceTimeBy(window * 2)
        runCurrent()
        assertEquals(emptyList<Long>(), deleted)
    }

    @Test
    fun `undo after the window does nothing`() = runTest {
        val deletes = deletes()
        deletes.schedule(listOf(1))
        advanceTimeBy(window + 1.seconds)
        runCurrent()
        deletes.undo()
        assertEquals(listOf(1L), deleted)
    }

    @Test
    fun `a second delete commits the first, and undo restores only the second`() = runTest {
        val deletes = deletes()
        deletes.schedule(listOf(1))
        deletes.schedule(listOf(2))
        runCurrent()
        assertEquals(listOf(1L), deleted)
        deletes.undo()
        assertEquals(emptySet<Long>(), deletes.hidden.value)
        advanceTimeBy(window * 2)
        runCurrent()
        assertEquals(listOf(1L), deleted)
    }

    @Test
    fun `the first batch's timer does not commit the second early`() = runTest {
        val deletes = deletes()
        deletes.schedule(listOf(1))
        advanceTimeBy(window - 1.seconds)
        deletes.schedule(listOf(2))
        // The first timer would fire here, one second in; batch 2 still has its full window.
        advanceTimeBy(2.seconds)
        runCurrent()
        assertEquals(listOf(1L), deleted)
        assertEquals(setOf(2L), deletes.hidden.value)
        advanceTimeBy(window)
        runCurrent()
        assertEquals(listOf(1L, 2L), deleted)
    }

    @Test
    fun `an item that cannot be deleted comes back and is reported`() = runTest {
        val deletes = deletes()
        results[2] = DeleteResult.Failed
        deletes.failed.test {
            deletes.schedule(listOf(1, 2))
            advanceTimeBy(window + 1.seconds)
            runCurrent()
            assertEquals(1, awaitItem())
        }
        assertEquals(listOf(1L), deleted)
        assertEquals(emptySet<Long>(), deletes.hidden.value)
    }
}
