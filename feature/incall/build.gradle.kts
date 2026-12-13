plugins {
    alias(libs.plugins.parlo.android.feature)
}

dependencies {
    implementation(projects.core.telecom)
    implementation(projects.core.recording)
    implementation(libs.androidx.core.ktx)
    implementation(libs.haze.blur)
    implementation(libs.coil.compose)
}
