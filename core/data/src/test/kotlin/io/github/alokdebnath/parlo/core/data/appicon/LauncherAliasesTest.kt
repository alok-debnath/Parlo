package io.github.alokdebnath.parlo.core.data.appicon

import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
import io.github.alokdebnath.parlo.core.model.AppIcon
import io.github.alokdebnath.parlo.core.model.LauncherLook
import io.github.alokdebnath.parlo.core.model.LauncherNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherAliasesTest {
    /** The package manager's view: every alias not listed is at its manifest default. */
    private fun states(vararg set: Pair<String, Int>): (String) -> Int {
        val map = set.toMap()
        return { map[it] ?: COMPONENT_ENABLED_STATE_DEFAULT }
    }

    /** The state [AppIconSwitcher.select] leaves behind. */
    private fun selected(look: LauncherLook): (String) -> Int {
        val on = LauncherAliases.of(look).toSet()
        return { if (it in on) COMPONENT_ENABLED_STATE_ENABLED else COMPONENT_ENABLED_STATE_DISABLED }
    }

    @Test
    fun `twenty-four aliases, each named once`() {
        val all = LauncherAliases.looks.flatMap(LauncherAliases::of)
        assertEquals(24, all.size)
        assertEquals(24, all.toSet().size)
        assertTrue(LauncherAliases.looks.all { LauncherAliases.of(it)[1].startsWith("Contacts") })
        assertTrue(LauncherAliases.looks.all { LauncherAliases.of(it)[2].startsWith("Messages") })
    }

    @Test
    fun `the parlo names keep the aliases from before`() {
        assertEquals(
            listOf("IconEcho", "ContactsEcho", "MessagesEcho"),
            LauncherAliases.of(LauncherLook(AppIcon.Echo, LauncherNames.Parlo)),
        )
    }

    @Test
    fun `a new install shows the cradle icon with phone and contacts names`() {
        val state = states()
        assertEquals(LauncherLook(AppIcon.Cradle, LauncherNames.System), LauncherAliases.current(state))
        assertFalse(LauncherAliases.needsRepair(LauncherAliases.current(state), state))
    }

    @Test
    fun `every look reads back after it is selected`() {
        LauncherAliases.looks.forEach { look ->
            val state = selected(look)
            assertEquals(look, LauncherAliases.current(state))
            assertFalse(LauncherAliases.needsRepair(look, state))
        }
    }

    @Test
    fun `an icon picked before names existed is kept, and the new default is put away`() {
        // Echo picked in an older version: its pair enabled, the old Cradle pair disabled; the new
        // System aliases have never been touched, so the manifest turns the Cradle pair on.
        val state = states(
            "IconEcho" to COMPONENT_ENABLED_STATE_ENABLED,
            "ContactsEcho" to COMPONENT_ENABLED_STATE_ENABLED,
            "IconCradle" to COMPONENT_ENABLED_STATE_DISABLED,
            "ContactsCradle" to COMPONENT_ENABLED_STATE_DISABLED,
        )
        val look = LauncherAliases.current(state)
        assertEquals(LauncherLook(AppIcon.Echo, LauncherNames.Parlo), look)
        assertTrue(LauncherAliases.needsRepair(look, state))
    }

    @Test
    fun `a half-done switch needs repair`() {
        val look = LauncherLook(AppIcon.Fold, LauncherNames.System)
        val state = states(
            "IconFoldSystem" to COMPONENT_ENABLED_STATE_ENABLED,
            "ContactsFoldSystem" to COMPONENT_ENABLED_STATE_DISABLED,
        )
        assertEquals(look, LauncherAliases.current(state))
        assertTrue(LauncherAliases.needsRepair(look, state))
    }

    @Test
    fun `nothing on falls back to the default`() {
        val state: (String) -> Int = { COMPONENT_ENABLED_STATE_DISABLED }
        assertEquals(LauncherLook(), LauncherAliases.current(state))
        assertTrue(LauncherAliases.needsRepair(LauncherLook(), state))
    }
}
