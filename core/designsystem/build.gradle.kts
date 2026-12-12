plugins {
    alias(libs.plugins.parlo.android.library)
    alias(libs.plugins.parlo.android.compose)
}

dependencies {
    api(projects.core.model)
    api(libs.androidx.compose.material.icons.extended)
    implementation(libs.coil.compose)
    implementation(libs.androidx.activity.compose)
}
