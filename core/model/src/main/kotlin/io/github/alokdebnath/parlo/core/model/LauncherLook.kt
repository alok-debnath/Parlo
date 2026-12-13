package io.github.alokdebnath.parlo.core.model

/** The launcher icon styles Parlo ships, each with a Phone icon and a matching Contacts icon. */
enum class AppIcon { Cradle, Echo, Embrace, Fold }

/** What the two launcher icons are called. The default, [System], reads like a phone's own apps. */
enum class LauncherNames {
    /** "Phone" and "Contacts". */
    System,

    /** "Parlo" and "Parlo Contacts". */
    Parlo,
}

/** How Parlo shows on the home screen: an icon style and the names under its two icons. */
data class LauncherLook(val icon: AppIcon = AppIcon.Cradle, val names: LauncherNames = LauncherNames.System)
