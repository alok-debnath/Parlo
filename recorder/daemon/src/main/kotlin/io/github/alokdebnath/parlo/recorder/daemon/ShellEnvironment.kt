package io.github.alokdebnath.parlo.recorder.daemon

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.app.Application
import android.app.Instrumentation
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Looper
import android.os.Process

/**
 * Makes a bare `app_process` look enough like an app for the audio framework.
 *
 * A process started by `app_process` has no `ActivityThread`, no application and no package
 * name. `AudioRecord` asks for all three to decide whose permissions apply, so this installs a
 * stand-in `ActivityThread` whose application is the shell package (`com.android.shell`), the
 * package that holds `CAPTURE_AUDIO_OUTPUT` for this UID.
 *
 * The approach follows scrcpy's `Workarounds` (Apache-2.0), which records device audio the
 * same way.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi")
internal object ShellEnvironment {
    const val SHELL_PACKAGE = "com.android.shell"

    private val activityThreadClass by lazy { Class.forName("android.app.ActivityThread") }

    private lateinit var activityThread: Any

    /** The context to hand to Android APIs; valid after [install]. */
    lateinit var context: Context
        private set

    /** Call once, on the main thread, before anything touches audio. */
    fun install() {
        prepareMainLooper()
        activityThread = activityThreadClass.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        activityThreadClass.field("sCurrentActivityThread").set(null, activityThread)
        activityThreadClass.field("mSystemThread").setBoolean(activityThread, true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) attempt("configuration", ::fillConfigurationController)
        attempt("app info", ::fillAppInfo)
        val systemContext = activityThreadClass.getDeclaredMethod("getSystemContext").invoke(activityThread) as Context
        context = ShellContext(systemContext)
        attempt("app context", ::fillApplication)
    }

    /**
     * `ActivityThread`'s constructor creates a `Handler`, which needs a looper on this thread.
     * `Looper.prepareMainLooper()` is refused once a main looper exists, so set it up directly.
     */
    private fun prepareMainLooper() {
        if (Looper.myLooper() == null) Looper.prepare()
        val looper = Looper.myLooper()
        Looper::class.java.field("sMainLooper").set(null, looper)
    }

    private fun fillAppInfo() {
        val bindDataClass = Class.forName("android.app.ActivityThread\$AppBindData")
        val bindData = bindDataClass.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        bindDataClass.field("appInfo").set(bindData, ApplicationInfo().apply { packageName = SHELL_PACKAGE })
        activityThreadClass.field("mBoundApplication").set(activityThread, bindData)
    }

    private fun fillApplication() {
        val application = Instrumentation.newApplication(Application::class.java, context)
        activityThreadClass.field("mInitialApplication").set(activityThread, application)
    }

    private fun fillConfigurationController() {
        val controllerClass = Class.forName("android.app.ConfigurationController")
        val internalClass = Class.forName("android.app.ActivityThreadInternal")
        val controller = controllerClass.getDeclaredConstructor(internalClass)
            .apply { isAccessible = true }
            .newInstance(activityThread)
        activityThreadClass.field("mConfigurationController").set(activityThread, controller)
    }

    /** Some ROMs lack a field; recording usually still works, so log and go on. */
    private fun attempt(what: String, block: () -> Unit) {
        runCatching(block).onFailure { DaemonLog.warn("Could not set up $what: $it") }
    }

    private fun Class<*>.field(name: String) = getDeclaredField(name).apply { isAccessible = true }
}

/** A context that presents itself as the shell package, owned by the shell UID. */
internal class ShellContext(base: Context) : ContextWrapper(base) {
    override fun getPackageName(): String = ShellEnvironment.SHELL_PACKAGE

    override fun getOpPackageName(): String = ShellEnvironment.SHELL_PACKAGE

    @TargetApi(Build.VERSION_CODES.S)
    override fun getAttributionSource(): AttributionSource = AttributionSource.Builder(Process.SHELL_UID)
        .setPackageName(ShellEnvironment.SHELL_PACKAGE)
        .build()

    override fun getApplicationContext(): Context = this
}
