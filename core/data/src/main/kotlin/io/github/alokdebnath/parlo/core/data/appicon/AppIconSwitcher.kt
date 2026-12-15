package io.github.alokdebnath.parlo.core.data.appicon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.model.AppIcon
import io.github.alokdebnath.parlo.core.model.LauncherLook
import io.github.alokdebnath.parlo.core.model.LauncherNames
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Switches how Parlo shows on the home screen by enabling one set of the manifest's launcher
 * aliases and disabling the others. Android can only rename a launcher entry through a separate
 * alias, so there is a set per icon style and set of names: 4 styles x 2 names x (Phone, Contacts, Messages).
 * The package manager is the source of truth, so the choice survives backup and restore with no setting.
 */
@Singleton
class AppIconSwitcher @Inject constructor(@ApplicationContext private val context: Context) {
    private val packageManager get() = context.packageManager
    private val lock = Mutex()

    /** Alias class names come from the app's namespace, not its application id, which debug builds suffix. */
    private fun component(alias: String) = ComponentName(context.packageName, "$NAMESPACE.$alias")

    private fun state(alias: String) = packageManager.getComponentEnabledSetting(component(alias))

    /** The look in use, as [LauncherAliases.current] reads it from the package manager. */
    fun current(): LauncherLook = LauncherAliases.current(::state)

    /**
     * Changes the look with [transform], off the main thread and one change at a time, each from
     * the look the last one left. Once begun a switch runs to the end, even if the screen that
     * asked for it closes. Returns the look the package manager then really has.
     */
    suspend fun update(transform: (LauncherLook) -> LauncherLook): LauncherLook = locked {
        runCatching { select(transform(current())) }.onFailure { Log.e(TAG, "Launcher look not switched", it) }
        current()
    }

    /**
     * Puts the aliases right if more than one set is on, or a set is half on: after an
     * interrupted switch, or after an update changed which set the manifest enables (or added an alias to every set). Keeps the
     * look [current] reports. Returns it.
     */
    suspend fun repair(): LauncherLook = locked {
        val look = current()
        if (LauncherAliases.needsRepair(look, ::state)) {
            runCatching { select(look) }.onFailure { Log.e(TAG, "Launcher aliases not repaired", it) }
        }
        look
    }

    private suspend fun <T> locked(block: () -> T): T =
        withContext(Dispatchers.IO + NonCancellable) { lock.withLock { block() } }

    /**
     * Enables [look]'s set first and only then disables the rest, so the app always has launcher
     * entries. It checks every alias, so an interrupted switch is put right by the next one, but
     * only writes the ones that differ: each write makes the launcher reload Parlo's icons.
     */
    private fun select(look: LauncherLook) {
        val wanted = LauncherAliases.of(look)
        wanted.forEach { setIfNeeded(it, look, on = true) }
        LauncherAliases.looks.filter { it != look }.forEach { other ->
            LauncherAliases.of(other).forEach { setIfNeeded(it, other, on = false) }
        }
    }

    private fun setIfNeeded(alias: String, owner: LauncherLook, on: Boolean) {
        if (LauncherAliases.isOn(alias, owner, ::state) == on) return
        set(
            alias,
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        )
    }

    private fun set(alias: String, state: Int) {
        packageManager.setComponentEnabledSetting(component(alias), state, PackageManager.DONT_KILL_APP)
    }

    private companion object {
        const val NAMESPACE = "io.github.alokdebnath.parlo"
        const val TAG = "AppIconSwitcher"
    }
}

/**
 * The launcher aliases in the app manifest, and how their enabled states read as a [LauncherLook].
 * Each look has a Phone alias and a Contacts alias (the Contacts ones start with "Contacts", which
 * the app's LauncherActivity uses to open on the Contacts tab). The "Parlo" names keep the alias names from
 * before there was a choice of names, so a look picked then is still recognised.
 */
internal object LauncherAliases {
    /** Every look, in the order an ambiguous state is resolved. */
    val looks: List<LauncherLook> =
        LauncherNames.entries.flatMap { names -> AppIcon.entries.map { LauncherLook(it, names) } }

    /** The only look whose aliases the manifest enables. */
    val manifestDefault = LauncherLook()

    /** [look]'s Phone alias, then its Contacts and Messages aliases. */
    fun of(look: LauncherLook): List<String> {
        val suffix = when (look.names) {
            LauncherNames.Parlo -> ""
            LauncherNames.System -> "System"
        }
        return listOf(
            "Icon${look.icon.name}$suffix",
            "Contacts${look.icon.name}$suffix",
            "Messages${look.icon.name}$suffix",
        )
    }

    /** Whether [alias], one of [look]'s, is on: enabled by Parlo, or left at a manifest default that is on. */
    fun isOn(alias: String, look: LauncherLook, state: (String) -> Int) = when (state(alias)) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> look == manifestDefault
        else -> false
    }

    /**
     * The look in use given each alias's enabled [state]. A Phone alias Parlo enabled wins over one
     * only the manifest enables: after an update that changed the manifest's default, both can be
     * on until [AppIconSwitcher.repair] runs. If nothing is on, the manifest default.
     */
    fun current(state: (String) -> Int): LauncherLook =
        looks.firstOrNull { state(of(it).first()) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
            ?: looks.firstOrNull { isOn(of(it).first(), it, state) }
            ?: manifestDefault

    /** True unless exactly [look]'s aliases are on. */
    fun needsRepair(look: LauncherLook, state: (String) -> Int): Boolean = looks.any { other ->
        of(other).any { alias -> isOn(alias, other, state) != (other == look) }
    }
}
