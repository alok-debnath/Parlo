package io.github.alokdebnath.parlo.core.data.appicon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * The launcher icon styles Parlo ships. Each is a pair of `<activity-alias>` entries in the app manifest: the
 * phone icon ([alias]) and the Contacts icon ([contactsAlias]), which are switched together.
 */
enum class AppIcon(internal val alias: String, internal val contactsAlias: String) {
    Cradle("IconCradle", "ContactsCradle"),
    Echo("IconEcho", "ContactsEcho"),
    Embrace("IconEmbrace", "ContactsEmbrace"),
    Fold("IconFold", "ContactsFold"),
}

/**
 * Switches the launcher icon by enabling one pair of the manifest's icon aliases and disabling the others.
 * The package manager is the source of truth, so the choice survives backup and restore with no setting.
 */
class AppIconSwitcher @Inject constructor(@ApplicationContext private val context: Context) {
    private val packageManager get() = context.packageManager

    /** Alias class names come from the app's namespace, not its application id, which debug builds suffix. */
    private fun AppIcon.component() = ComponentName(context.packageName, "$NAMESPACE.$alias")

    private fun AppIcon.contactsComponent() = ComponentName(context.packageName, "$NAMESPACE.$contactsAlias")

    /**
     * The icon in use. An alias left at its default state follows the manifest: only [AppIcon.Cradle] is on.
     * If nothing is enabled, Cradle is reported and the next [select] repairs the state.
     * The phone alias is the source of truth; the Contacts alias is made to match on [select].
     */
    fun current(): AppIcon = AppIcon.entries.firstOrNull { icon ->
        when (packageManager.getComponentEnabledSetting(icon.component())) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == AppIcon.Cradle
            else -> false
        }
    } ?: AppIcon.Cradle

    /**
     * Enables the [icon] pair first and only then disables the rest, so the app always has launcher entries.
     * It always sets the full state, so an interrupted switch is put right by the next one.
     */
    fun select(icon: AppIcon) {
        set(icon.component(), PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        set(icon.contactsComponent(), PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        AppIcon.entries.filter { it != icon }.forEach {
            set(it.component(), PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
            set(it.contactsComponent(), PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }
    }

    private fun set(component: ComponentName, state: Int) {
        packageManager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
    }

    private companion object {
        const val NAMESPACE = "io.github.alokdebnath.parlo"
    }
}
