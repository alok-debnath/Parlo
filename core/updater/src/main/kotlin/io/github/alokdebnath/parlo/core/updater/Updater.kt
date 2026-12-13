package io.github.alokdebnath.parlo.core.updater

import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.alokdebnath.parlo.core.data.di.ApplicationScope
import io.github.alokdebnath.parlo.core.data.updates.AppUpdate
import io.github.alokdebnath.parlo.core.data.updates.AppUpdates
import io.github.alokdebnath.parlo.core.data.updates.UpdateFailure
import io.github.alokdebnath.parlo.core.data.updates.UpdateStatus
import io.github.alokdebnath.parlo.core.data.updates.isWorking
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Whether a check on start is due: the last one was a day or more ago (or the clock went back). */
internal fun checkDue(lastCheckMillis: Long, nowMillis: Long): Boolean =
    nowMillis - lastCheckMillis >= DAY_MILLIS || nowMillis < lastCheckMillis

private const val DAY_MILLIS = 24L * 60 * 60 * 1000

/**
 * Checks GitHub for a newer release, downloads it to the app's cache, checks it is a genuine newer
 * Parlo ([ApkVerifier]) and hands it to Android's installer. Checks in the background fail
 * quietly; only a check the user asked for reports that it could not get an answer.
 */
@Singleton
internal class Updater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: UpdateStore,
    private val github: GitHubReleases,
    private val verifier: ApkVerifier,
    private val installer: UpdateInstaller,
    @ApplicationScope private val scope: CoroutineScope,
) : AppUpdates {
    override val isSupported = true

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Unknown)
    override val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    override val autoCheck: Flow<Boolean> = store.autoCheck
    override val dismissedVersion: Flow<String?> = store.dismissedVersion

    /** The release on offer, if any. */
    @Volatile private var offer: ReleaseOffer? = null

    /** The downloaded APK for [offer], once it passed every check. */
    @Volatile private var checkedApk: File? = null

    /** Android's "Update this app?" screen for the install under way. */
    @Volatile private var pendingConfirmation: Intent? = null

    /** When updating stopped to ask for the install permission. */
    @Volatile private var askedPermissionAt = 0L

    /** One check, download or install at a time. */
    private val busy = Mutex()
    private var updateJob: Job? = null
    private val started = AtomicBoolean(false)

    private val updatesDir get() = File(context.cacheDir, "updates")

    override fun start() {
        if (!started.compareAndSet(false, true)) return
        (context.applicationContext as Application).registerActivityLifecycleCallbacks(ReturnWatcher())
        scope.launch {
            busy.withLock { restore() }
            if (store.autoCheck.first()) {
                UpdateCheckWorker.schedule(context)
                if (checkDue(store.lastCheckMillis(), System.currentTimeMillis())) checkNow(userAsked = false)
            } else {
                UpdateCheckWorker.cancel(context)
            }
        }
    }

    override fun check() {
        scope.launch { checkNow(userAsked = true) }
    }

    /** Asks GitHub for the latest release. Does nothing while an update is under way. */
    suspend fun checkNow(userAsked: Boolean) {
        // A background check has nothing to add while another check or an update runs.
        if (!userAsked && busy.isLocked) return
        if (inProgress()) return
        // Shown at once, even if a background check is still finishing first.
        if (userAsked) _status.value = UpdateStatus.Checking
        busy.withLock {
            if (inProgress()) return
            val (cached, etag) = store.cachedRelease()
            val now = System.currentTimeMillis()
            val answer = github.latest(etag.takeIf { cached != null })
            // Counts as the day's check even without an answer, so opening Parlo doesn't ask again.
            store.markChecked(now)
            val release = when (answer) {
                // A page that isn't a release (a Wi-Fi sign-in page) is no answer either.
                is LatestRelease.Fresh -> parseRelease(answer.body)?.also {
                    store.saveRelease(it.toJson(), answer.etag, now)
                }

                LatestRelease.NotModified -> cached?.let(::parseRelease)

                is LatestRelease.Unavailable -> null
            }
            when {
                release != null -> show(release)

                // An update already known from an earlier answer is still worth showing.
                userAsked -> _status.value = offer?.let { UpdateStatus.Available(it.toUpdate()) }
                    ?: UpdateStatus.CheckFailed(offline = (answer as? LatestRelease.Unavailable)?.offline == true)
            }
        }
    }

    override fun update() {
        // Android is already asking: show its screen again rather than start over, which would
        // cancel the install it is asking about.
        if (_status.value is UpdateStatus.Installing) {
            pendingConfirmation?.let(::launch)
            return
        }
        if (updateJob?.isActive == true) return
        updateJob = scope.launch {
            busy.withLock {
                val current = offer ?: return@withLock
                try {
                    runUpdate(current)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Whatever went wrong, the card must not keep spinning.
                    Log.w(TAG, "Update failed", e)
                    _status.value = UpdateStatus.Failed(current.toUpdate(), UpdateFailure.Download)
                }
            }
        }
    }

    override fun dismiss(version: String) {
        scope.launch { store.setDismissed(version) }
    }

    override fun setAutoCheck(enabled: Boolean) {
        scope.launch {
            store.setAutoCheck(enabled)
            if (enabled) {
                UpdateCheckWorker.schedule(context)
                if (checkDue(store.lastCheckMillis(), System.currentTimeMillis())) checkNow(userAsked = false)
            } else {
                UpdateCheckWorker.cancel(context)
            }
        }
    }

    /** The installer needs the user to confirm; shows its screen. */
    fun onConfirmationNeeded(confirm: Intent?) {
        pendingConfirmation = confirm
        val shown = confirm != null && launch(confirm)
        val update = (_status.value as? UpdateStatus.WithUpdate)?.update ?: return
        if (!shown) _status.value = UpdateStatus.Failed(update, UpdateFailure.Install)
    }

    /** The install ended. On success Android replaces Parlo, so this process rarely sees it. */
    fun onInstallFinished(result: Int) {
        pendingConfirmation = null
        val update = (_status.value as? UpdateStatus.WithUpdate)?.update ?: return
        _status.value = when (result) {
            PackageInstaller.STATUS_SUCCESS -> UpdateStatus.UpToDate

            // The user said no on Android's screen: back to offering it, nothing went wrong.
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateStatus.Available(update)

            else -> UpdateStatus.Failed(update, UpdateFailure.Install)
        }
    }

    /** Shows what the last answer from GitHub, kept from an earlier run, offers. */
    private suspend fun restore() {
        val (cached, _) = store.cachedRelease()
        if (cached != null) show(parseRelease(cached))
        // Downloads for any other version are no use any more.
        val keep = offer?.let(::apkFile)
        updatesDir.listFiles()?.filter { it != keep }?.forEach(File::delete)
    }

    private fun show(release: GitHubRelease?) {
        val newOffer = offerFrom(release, installedVersionName())
        val current = _status.value
        // The same update again: keep where the user is with it (waiting for permission, failed).
        if (newOffer != null && current is UpdateStatus.WithUpdate && current.update.version == newOffer.version) {
            offer = newOffer
            return
        }
        checkedApk = null
        offer = newOffer
        _status.value = newOffer?.let { UpdateStatus.Available(it.toUpdate()) } ?: UpdateStatus.UpToDate
    }

    private suspend fun runUpdate(offer: ReleaseOffer) {
        val update = offer.toUpdate()
        val apk = checkedApk?.takeIf(File::isFile) ?: download(offer, update) ?: return
        checkedApk = apk
        install(update, apk)
    }

    /** The checked APK for [offer], downloading it unless a complete one is already there; null on failure. */
    private suspend fun download(offer: ReleaseOffer, update: AppUpdate): File? {
        val file = apkFile(offer)
        val complete = file.isFile && offer.apkSize > 0 && file.length() == offer.apkSize
        if (!complete) {
            updatesDir.mkdirs()
            _status.value = UpdateStatus.Downloading(update, 0f)
            var shownPercent = 0
            val downloaded = github.download(offer.apkUrl, file, offer.apkSize) { progress ->
                val percent = (progress * 100).toInt()
                if (percent != shownPercent) {
                    shownPercent = percent
                    _status.value = UpdateStatus.Downloading(update, progress)
                }
            }
            if (!downloaded) {
                _status.value = UpdateStatus.Failed(update, UpdateFailure.Download)
                return null
            }
        }
        _status.value = UpdateStatus.Verifying(update)
        val failure = when (verifier.check(file, offer.version)) {
            ApkCheck.Ok -> return file
            ApkCheck.NotNewer -> UpdateFailure.NotNewer
            ApkCheck.Unreadable -> UpdateFailure.Download
            ApkCheck.WrongApp, ApkCheck.WrongSigner, ApkCheck.WrongVersion -> UpdateFailure.NotGenuine
        }
        file.delete()
        _status.value = UpdateStatus.Failed(update, failure)
        return null
    }

    private suspend fun install(update: AppUpdate, apk: File) {
        if (!installer.allowed()) {
            // ReturnWatcher carries on once the user comes back having allowed it.
            askedPermissionAt = SystemClock.elapsedRealtime()
            _status.value = UpdateStatus.NeedsPermission(update)
            return
        }
        pendingConfirmation = null
        _status.value = UpdateStatus.Installing(update)
        if (!installer.install(apk)) _status.value = UpdateStatus.Failed(update, UpdateFailure.Install)
    }

    private fun inProgress() = _status.value.let { it.isWorking || it is UpdateStatus.Installing }

    private fun apkFile(offer: ReleaseOffer) = File(updatesDir, "parlo-${offer.version}.apk")

    private fun installedVersionName(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    } catch (_: PackageManager.NameNotFoundException) {
        ""
    }

    private fun launch(intent: Intent): Boolean = try {
        // Parlo is on screen when this comes (the user just tapped Update), so it may start an activity.
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No installer screen", e)
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Not allowed to open the installer", e)
        false
    }

    /**
     * Carries on installing when the user comes back to Parlo from "Install unknown apps" having
     * allowed it, so they don't have to find the Update button again.
     */
    private inner class ReturnWatcher : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            // Only soon after asking: Android's install screen must not pop up later out of the
            // blue, such as over a call. After that, the card's "Install" carries on.
            val recent = SystemClock.elapsedRealtime() - askedPermissionAt < AUTO_CONTINUE_MILLIS
            if (_status.value is UpdateStatus.NeedsPermission && recent && installer.allowed()) update()
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private companion object {
        const val TAG = "Updater"
        const val AUTO_CONTINUE_MILLIS = 10L * 60 * 1000
    }
}
