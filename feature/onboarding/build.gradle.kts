plugins {
    alias(libs.plugins.parlo.android.feature)
}

dependencies {
    implementation(projects.core.telecom)
    implementation(projects.core.messaging)
    implementation(libs.androidx.core.ktx)
}
