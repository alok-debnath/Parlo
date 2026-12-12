plugins {
    alias(libs.plugins.parlo.android.feature)
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.telecom)
    implementation(projects.core.recording)
    implementation(libs.androidx.activity.compose)
}
