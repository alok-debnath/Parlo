plugins {
    alias(libs.plugins.parlo.android.feature)
}

dependencies {
    implementation(projects.core.telecom)
    implementation(libs.androidx.activity.compose)
}
