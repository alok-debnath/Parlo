package io.github.alokdebnath.parlo.core.data.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import io.github.alokdebnath.parlo.core.model.CallStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class CallDesignPreferencesTest {
    @Test
    fun `a new install gets the poster design`() {
        assertEquals(CallStyle.Poster, preferencesOf().callStyle())
    }

    @Test
    fun `the old default saved alongside other settings reads as never chosen`() {
        assertEquals(CallStyle.Poster, preferencesOf(CallDesignKeys.legacy to "OneUi").callStyle())
    }

    @Test
    fun `a design picked before the change is kept`() {
        assertEquals(CallStyle.Classic, preferencesOf(CallDesignKeys.legacy to "Classic").callStyle())
    }

    @Test
    fun `a design picked now wins over the old key`() {
        val prefs = preferencesOf(CallDesignKeys.legacy to "Classic", CallDesignKeys.design to "OneUi")
        assertEquals(CallStyle.OneUi, prefs.callStyle())
    }

    @Test
    fun `an unknown name falls back to the default`() {
        assertEquals(CallStyle.Poster, preferencesOf(CallDesignKeys.design to "Gone").callStyle())
    }

    @Test
    fun `saving other settings does not pin the design`() {
        val prefs = mutablePreferencesOf()
        prefs.writeCallStyle(previous = CallStyle.Poster, next = CallStyle.Poster)
        assertEquals(null, prefs[CallDesignKeys.design])
    }

    @Test
    fun `picking the one ui design is remembered`() {
        val prefs = mutablePreferencesOf(CallDesignKeys.legacy to "OneUi")
        prefs.writeCallStyle(previous = CallStyle.Poster, next = CallStyle.OneUi)
        assertEquals(CallStyle.OneUi, prefs.callStyle())
        assertEquals(null, prefs[CallDesignKeys.legacy])
    }
}
