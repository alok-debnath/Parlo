plugins {
    alias(libs.plugins.parlo.android.application)
    alias(libs.plugins.parlo.android.compose)
    alias(libs.plugins.parlo.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.alokdebnath.parlo"

    defaultConfig {
        applicationId = "io.github.alokdebnath.parlo"
        versionCode = 1
        versionName = "0.1.0"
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    implementation(projects.core.recorder)
    implementation(projects.feature.dialer)
    implementation(projects.feature.recents)
    implementation(projects.feature.contacts)
    implementation(projects.feature.recordings)
    implementation(projects.feature.settings)
    implementation(projects.feature.incall)
    implementation(projects.recorder.daemon)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.json)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

tasks.named("preBuild") {
    dependsOn(":installGitHooks")
}

// ./gradlew :app:runDebug               install the debug build and open it
// ./gradlew :app:runDebug --continuous  do that again after every saved change
// With several devices connected, pick one with ANDROID_SERIAL=<serial>.
val adbExecutable = androidComponents.sdkComponents.adb
val debugComponent = "io.github.alokdebnath.parlo.debug/io.github.alokdebnath.parlo.MainActivity"
tasks.register<Exec>("runDebug") {
    description = "Installs the debug build and opens it."
    group = "install"
    dependsOn("installDebug")
    val adb = adbExecutable
    val component = debugComponent
    doFirst { executable = adb.get().asFile.absolutePath }
    args("shell", "am", "start", "-n", component)
}
