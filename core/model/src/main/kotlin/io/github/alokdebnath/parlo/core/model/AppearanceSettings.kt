package io.github.alokdebnath.parlo.core.model

data class AppearanceSettings(
    val themeStyle: ThemeStyle = ThemeStyle.Adaptive,
    val darkMode: DarkMode = DarkMode.System,
    /**
     * Frosted glass behind menus, the tab bar and call buttons. Off gives solid or translucent
     * surfaces instead, which are simpler and cheaper to draw.
     */
    val blurEffects: Boolean = true,
    /**
     * Messages as an app of its own: opened from its own icon into its own window, with no Messages
     * tab beside the phone's tabs. Off keeps everything in one app.
     */
    val separateMessages: Boolean = false,
)

/** Which palette Parlo uses. */
enum class ThemeStyle {
    /** Parlo's own palette: grouped greys with a blue accent. Stored as "Classic" for old backups. */
    Classic,

    /**
     * The device's Material You colours (Android 12+), in whatever palette style the user picked
     * for the system, such as tonal or expressive; falls back to Classic below Android 12. The default.
     */
    Adaptive,
}

/** Light, dark, or following the system. */
enum class DarkMode { System, Light, Dark }

data class ContactSettings(
    val sortByFamilyName: Boolean = false,
    val familyNameFirst: Boolean = false,
    /**
     * Where new contacts are saved: the last place one was saved, so the choice is remembered. Null
     * until the first save, which then goes to the device.
     */
    val defaultAccount: ContactAccount? = null,
    /** Ask where to save each new contact, instead of remembering [defaultAccount]. */
    val askForAccount: Boolean = false,
    /** [ContactAccount.key]s whose contacts the contact list hides. */
    val hiddenAccounts: Set<String> = emptySet(),
)
