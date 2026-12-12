package io.github.alokdebnath.parlo.core.model

data class AppearanceSettings(
    val themeStyle: ThemeStyle = ThemeStyle.Classic,
    val darkMode: DarkMode = DarkMode.System,
)

/** Which palette Parlo uses. */
enum class ThemeStyle {
    /** Monochrome with a red accent. */
    Classic,

    /** Colours taken from the wallpaper (Android 12+); falls back to Classic below that. */
    Adaptive,
}

/** Light, dark, or following the system. */
enum class DarkMode { System, Light, Dark }
