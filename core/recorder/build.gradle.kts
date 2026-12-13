plugins {
    alias(libs.plugins.parlo.android.library)
    alias(libs.plugins.parlo.hilt)
}

dependencies {
    api(projects.core.model)
    api(projects.core.recording)
    implementation(projects.core.adb)
    implementation(projects.core.data)
    implementation(projects.core.telecom)
    // The daemon's protocol; the daemon itself runs from the same APK.
    implementation(projects.recorder.daemon)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.android)
    // Only this full-build module may use Shizuku, so the Play build never contains it.
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
}
