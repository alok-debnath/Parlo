package io.github.alokdebnath.parlo.feature.contacts

import io.github.alokdebnath.parlo.core.data.contacts.ContactTrashRepository
import io.github.alokdebnath.parlo.core.data.contacts.ContactsRepository
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeleteWithUndoTest {
    private val restored = mutableListOf<Collection<Long>>()

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    /** Implements only the suspend calls a test needs; the interfaces are large and the rest never run. */
    private inline fun <reified T : Any> fake(crossinline handle: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            val real = args.orEmpty().filter { it !is Continuation<*> }.toTypedArray()
            handle(method.name, real)
        } as T

    private val contacts = fake<ContactsRepository> { name, args ->
        if (name == "delete") (args[0] as Collection<*>).map { (it as Long) + 100 } else null
    }
    private val trash = fake<ContactTrashRepository> { name, args ->
        if (name == "restore") restored += args[0] as Collection<Long>
        Unit
    }

    @Test
    fun undoRestoresWhatWasTrashed() = runTest {
        var undo: (() -> Unit)? = null
        var count = 0
        deleteWithUndo(
            contacts,
            trash,
            listOf(1L, 2L),
            onDeleted = { n, u ->
                count = n
                undo = u
            },
            onFailed = {},
        )
        advanceUntilIdle()
        assertEquals(2, count)
        undo!!.invoke()
        advanceUntilIdle()
        assertEquals(listOf<Collection<Long>>(listOf(101L, 102L)), restored)
    }

    @Test
    fun failureWhenNothingWasTrashed() = runTest {
        val none = fake<ContactsRepository> { _, _ -> emptyList<Long>() }
        var failed = false
        deleteWithUndo(none, trash, listOf(1L), onDeleted = { _, _ -> }, onFailed = { failed = true })
        advanceUntilIdle()
        assertTrue(failed)
    }
}
