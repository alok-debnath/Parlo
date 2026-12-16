package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DraftFieldTest {
    @Test
    fun delayedModelCannotReplaceMidWordEditsOrUndoABackspace() = runTest {
        val model = mutableStateOf("")
        val field = TextFieldState()
        val edits = mutableListOf<String>()
        backgroundScope.launch { field.bindDraft({ model.value }, edits::add) }
        runCurrent()

        fun flush() {
            Snapshot.sendApplyNotifications()
            runCurrent()
        }

        model.value = "Ada"
        flush()
        assertEquals("Ada", field.text.toString())
        field.edit { insert(1, "n") }
        flush()
        field.edit {
            delete(1, 2)
            selection = TextRange(1)
        }
        flush()
        model.value = "Anda"
        flush()
        assertEquals(TextRange(1), field.selection)
        assertEquals(listOf("Anda", "Ada"), edits)
        assertEquals("Ada", field.text.toString())
    }
}
