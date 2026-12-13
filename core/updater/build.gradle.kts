plugins {
    alias(libs.plugins.parlo.android.library)
    alias(libs.plugins.parlo.hilt)
    alias(libs.plugins.kotlin.serialization)
}

// The in-app updater for builds published on GitHub. app depends on it only when built with
// -Pparlo.distribution=github, so F-Droid and Play builds contain none of it.
dependencies {
    implementation(projects.core.data)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
}
