plugins {
    alias(libs.plugins.parlo.android.feature)
}

dependencies {
    implementation(projects.core.messaging)
    implementation(projects.core.telecom)
    implementation(libs.coil.compose)
}
