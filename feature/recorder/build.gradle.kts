plugins {
    alias(libs.plugins.parlo.android.feature)
}

// Only the full build includes this module: see the app's "play" flavor.
dependencies {
    implementation(projects.core.data)
    implementation(projects.core.recorder)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
