package io.github.alokdebnath.parlo.core.data.appicon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The launcher icons Parlo ships. Each is an `<activity-alias>` in the app manifest named by [alias]. */
enum class AppIcon(internal val alias: String) {
    Cradle("IconCradle"),
    Echo("IconEcho"),
    Embrace("IconEmbrace"),
    Fold("IconFold"),
}

/**
 * Switches the launcher icon by enabling one of the manifest's icon aliases and disabling the others.
 * The package manager is the source of truth, so the choice survives backup and restore with no setting.
 */
class AppIconSwitcher @Inject constructor(@ApplicationContext private val context: Context) {
    private val packageManager get() = context.packageManager

    /** Alias class names come from the app's namespace, not its application id, which debug builds suffix. */
    private fun AppIcon.component() = ComponentName(context.packageName, "$NAMESPACE.$alias")

    /**
     * The icon in use. An alias left at its default state follows the manifest: only [AppIcon.Cradle] is on.
     * If nothing is enabled, Cradle is reported and the next [select] repairs the state.
     */
    fun current(): AppIcon = AppIcon.entries.firstOrNull { icon ->
        when (packageManager.getComponentEnabledSetting(icon.component())) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == AppIcon.Cradle
            else -> false
        }
    } ?: AppIcon.Cradle

    /**
     * Enables [icon] first and only then disables the rest, so the app always has a launcher entry.
     * It always sets the full state, so an interrupted switch is put right by the next one.
     */
    fun select(icon: AppIcon) {
        set(icon, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        AppIcon.entries.filter { it != icon }.forEach { set(it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
    }

    private fun set(icon: AppIcon, state: Int) {
        packageManager.setComponentEnabledSetting(icon.component(), state, PackageManager.DONT_KILL_APP)
    }

    private companion object {
        const val NAMESPACE = "io.github.alokdebnath.parlo"
    }
}
