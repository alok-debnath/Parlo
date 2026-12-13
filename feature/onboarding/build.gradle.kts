plugins {
    alias(libs.plugins.parlo.android.feature)
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.telecom)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
