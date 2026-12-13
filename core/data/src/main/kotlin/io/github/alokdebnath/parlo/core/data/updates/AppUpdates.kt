package io.github.alokdebnath.parlo.core.data.updates

import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** A newer Parlo on GitHub: its [version] (such as "0.2.0") and the page with its release notes. */
data class AppUpdate(val version: String, val notesUrl: String)

/** Why an update was not installed. */
enum class UpdateFailure {
    /** The download stopped or came out the wrong size. */
    Download,

    /** The file is not a Parlo signed with the same key as the installed one. */
    NotGenuine,

    /** The file is not newer than the installed Parlo. */
    NotNewer,

    /** Android refused or failed the install. */
    Install,
}

/** Where updating stands. Every state from [Available] on carries the [AppUpdate] it is about. */
sealed interface UpdateStatus {
    /** Not checked yet, and nothing known from an earlier check. */
    data object Unknown : UpdateStatus

    /** A check the user asked for is under way. */
    data object Checking : UpdateStatus

    /** The installed Parlo is the newest. */
    data object UpToDate : UpdateStatus

    /** A check the user asked for found nothing: no connection ([offline]), or no release information. */
    data class CheckFailed(val offline: Boolean) : UpdateStatus

    data class Available(override val update: AppUpdate) : WithUpdate

    /** Downloading; [progress] is 0 to 1. */
    data class Downloading(override val update: AppUpdate, val progress: Float) : WithUpdate {
        /** [progress] in whole tens of percent (0, 10 ... 100), so the text changes only now and then. */
        val percent: Int get() = (progress * 10).toInt() * 10
    }

    /** Checking that the download is a genuine, newer Parlo. */
    data class Verifying(override val update: AppUpdate) : WithUpdate

    /** Downloaded and checked; Android needs the user to let Parlo install apps first. */
    data class NeedsPermission(override val update: AppUpdate) : WithUpdate

    /** Handed to Android, which asks the user to confirm. */
    data class Installing(override val update: AppUpdate) : WithUpdate

    data class Failed(override val update: AppUpdate, val reason: UpdateFailure) : WithUpdate

    /** A state about a particular update. */
    sealed interface WithUpdate : UpdateStatus {
        val update: AppUpdate
    }
}

/** True while a download or its check is running; the update can't be dismissed or restarted then. */
val UpdateStatus.isWorking: Boolean get() = this is UpdateStatus.Downloading || this is UpdateStatus.Verifying

/**
 * Parlo updating itself from its GitHub releases. Only builds published on GitHub have it
 * (`-Pparlo.distribution=github`, module `core:updater`): F-Droid does not allow apps that update
 * themselves, and Google Play updates its own. Every other build binds one where [isSupported] is
 * false and nothing ever changes, and the UI hides everything about updates.
 */
interface AppUpdates {
    val isSupported: Boolean

    val status: StateFlow<UpdateStatus>

    /** "Check for updates automatically": once a day, and when Parlo opens at most once a day. */
    val autoCheck: Flow<Boolean>

    /** The version whose card the user closed on Recents; null if none. */
    val dismissedVersion: Flow<String?>

    /** Called once when the app starts: restores what the last check found and checks if a day has passed. */
    fun start()

    /** Checks now, for the user's "Check for updates". */
    fun check()

    /** Downloads, checks and installs the update on offer, or carries on from where it stopped. */
    fun update()

    /** Hides the Recents card for [version]; a newer version shows it again. */
    fun dismiss(version: String)

    fun setAutoCheck(enabled: Boolean)
}

/** All releases, for "What's new" before any update is known. */
const val PARLO_RELEASES_URL = "https://github.com/alok-debnath/Parlo/releases"

/** Android's "Install unknown apps" switch for [packageName], which updating needs. */
fun installPermissionIntent(packageName: String): Intent =
    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri())
