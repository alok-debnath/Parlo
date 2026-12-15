import java.util.Properties

plugins {
    alias(libs.plugins.parlo.android.application)
    alias(libs.plugins.parlo.android.compose)
    alias(libs.plugins.parlo.hilt)
}

// The release key comes from PARLO_KEYSTORE_FILE, PARLO_KEYSTORE_PASSWORD, PARLO_KEY_ALIAS and
// PARLO_KEY_PASSWORD in CI, or from ~/.config/parlo/keystore.properties. Without either, release
// builds stay unsigned.
val releaseSigning: Map<String, String>? = run {
    val env = System.getenv()
    if (env["PARLO_KEYSTORE_FILE"] != null) {
        mapOf(
            "storeFile" to env.getValue("PARLO_KEYSTORE_FILE"),
            "storePassword" to env.getValue("PARLO_KEYSTORE_PASSWORD"),
            "keyAlias" to env.getValue("PARLO_KEY_ALIAS"),
            "keyPassword" to env.getValue("PARLO_KEY_PASSWORD"),
        )
    } else {
        val local = File(System.getProperty("user.home"), ".config/parlo/keystore.properties")
        local.takeIf { it.isFile }?.let { file ->
            Properties().apply { file.inputStream().use(::load) }
                .let { props -> props.stringPropertyNames().associateWith { props.getProperty(it) } }
        }
    }
}

// -Pparlo.distribution=github (the release workflow's APK) adds the in-app updater, core:updater,
// and its REQUEST_INSTALL_PACKAGES permission. F-Droid doesn't allow apps that update themselves,
// so every other full build leaves it out, and so does every play build.
val distribution: String? = providers.gradleProperty("parlo.distribution").orNull
require(distribution == null || distribution == "github") {
    "Unknown parlo.distribution \"$distribution\": use github, or leave it out"
}
val githubBuild = distribution == "github"

// -Pparlo.version=X.Y.Z comes from the release tag (vX.Y.Z); local builds fall back to 0.1.0. The
// versionCode follows from it, so every release gets a higher one.
val parloVersion: String = providers.gradleProperty("parlo.version").orNull ?: "0.1.0"
val parloVersionCode: Int = run {
    val parts = Regex("""(\d+)\.(\d+)\.(\d+)""").matchEntire(parloVersion)
        ?.groupValues?.drop(1)?.map { it.toIntOrNull() ?: Int.MAX_VALUE }
    require(parts != null && parts.all { it <= 99 }) {
        "parlo.version must be MAJOR.MINOR.PATCH with each part from 0 to 99, not \"$parloVersion\""
    }
    val (major, minor, patch) = parts
    major * 10_000 + minor * 100 + patch
}

android {
    namespace = "io.github.alokdebnath.parlo"

    signingConfigs {
        if (releaseSigning != null) {
            create("release") {
                storeFile = file(releaseSigning.getValue("storeFile"))
                storePassword = releaseSigning.getValue("storePassword")
                keyAlias = releaseSigning.getValue("keyAlias")
                keyPassword = releaseSigning.getValue("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "io.github.alokdebnath.parlo"
        versionCode = parloVersionCode
        versionName = parloVersion
    }

    // "play" leaves out the call recorder, which Google Play's policies don't allow.
    flavorDimensions += "distribution"
    productFlavors {
        create("full") {
            dimension = "distribution"
            isDefault = true
        }
        create("play") {
            dimension = "distribution"
        }
    }

    sourceSets {
        // Builds without the updater bind a stand-in that never offers an update.
        named("play") { kotlin.srcDir("src/noUpdater/kotlin") }
        if (!githubBuild) named("full") { kotlin.srcDir("src/noUpdater/kotlin") }
    }

    buildTypes {
        debug {
            // Lets a debug build sit next to a release build on the same phone.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    dependenciesInfo {
        // F-Droid rejects the encrypted dependency block Google Play adds to APKs.
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(projects.core.telecom)
    implementation(projects.core.recording)
    implementation(projects.feature.dialer)
    implementation(projects.feature.recents)
    implementation(projects.feature.contacts)
    implementation(projects.feature.search)
    implementation(projects.feature.recordings)
    implementation(projects.feature.settings)
    implementation(projects.feature.incall)
    implementation(projects.feature.onboarding)
    implementation(projects.feature.messages)
    implementation(projects.core.messaging)

    "fullImplementation"(projects.core.recorder)
    "fullImplementation"(projects.feature.recorder)
    "fullImplementation"(projects.recorder.daemon)
    if (githubBuild) "fullImplementation"(projects.core.updater)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
}

tasks.named("preBuild") {
    dependsOn(":installGitHooks")
}

// ./gradlew :app:runDebug [--continuous]: install the full debug build and open it (again after
// every saved change). With several devices connected, pick one with ANDROID_SERIAL=<serial>.
tasks.register<Exec>("runDebug") {
    description = "Installs the full debug build and opens it."
    group = "install"
    dependsOn("installFullDebug")
    val adb = androidComponents.sdkComponents.adb
    doFirst { executable = adb.get().asFile.absolutePath }
    args("shell", "am", "start", "-n", "io.github.alokdebnath.parlo.debug/io.github.alokdebnath.parlo.MainActivity")
}
