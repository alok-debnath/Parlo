package io.github.alokdebnath.parlo.core.model

data class AppearanceSettings(
    val themeStyle: ThemeStyle = ThemeStyle.Classic,
    val darkMode: DarkMode = DarkMode.System,
)

/** Which palette Parlo uses. */
enum class ThemeStyle {
    /** Parlo's own palette: grouped greys with a blue accent. Stored as "Classic" for old backups. */
    Classic,

    /** Colours taken from the wallpaper (Android 12+); falls back to Classic below that. */
    Adaptive,
}

/** Light, dark, or following the system. */
enum class DarkMode { System, Light, Dark }

data class ContactSettings(
    val sortByFamilyName: Boolean = false,
    val familyNameFirst: Boolean = false,
    /** Where new contacts are saved; null means ask, or the device when there is only one place. */
    val defaultAccount: ContactAccount? = null,
    /** [ContactAccount.key]s whose contacts the contact list hides. */
    val hiddenAccounts: Set<String> = emptySet(),
)
