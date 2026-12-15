package io.github.alokdebnath.parlo.feature.onboarding

import android.Manifest
import android.annotation.SuppressLint
import android.os.Build

/** The pages of the first-run setup, in order. */
enum class SetupStep { Welcome, PhoneApp, MessagesApp, Permissions, Look, Recording }

/** The setup's pages: the call recording hint only where the build can record calls. */
fun setupSteps(offerRecording: Boolean): List<SetupStep> =
    SetupStep.entries.filter { it != SetupStep.Recording || offerRecording }

/**
 * Whether to show the setup when the app starts. Never again once it was finished or skipped.
 * Not either when Parlo already is the phone app: that is someone updating (or restoring) a Parlo
 * they set up before, who has no use for a welcome.
 */
fun needsSetup(setupDone: Boolean, isDefaultDialer: Boolean): Boolean = !setupDone && !isDefaultDialer

/** What the permissions page asks for, one group per line, each with the Android version it starts at. */
enum class SetupPermission(val permissions: List<String>, val minSdk: Int = Build.VERSION_CODES.Q) {
    Contacts(listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)),
    CallLog(listOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG)),
    Phone(
        listOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_PHONE_NUMBERS,
            Manifest.permission.ANSWER_PHONE_CALLS,
        ),
    ),

    // Only asked for from minSdk, which [on] checks.
    @SuppressLint("InlinedApi")
    Notifications(listOf(Manifest.permission.POST_NOTIFICATIONS), minSdk = Build.VERSION_CODES.TIRAMISU),
    ;

    companion object {
        /** The groups this Android version has. */
        fun on(sdk: Int): List<SetupPermission> = entries.filter { sdk >= it.minSdk }
    }
}
