plugins {
    alias(libs.plugins.parlo.android.library)
    alias(libs.plugins.parlo.android.compose)
}

dependencies {
    api(projects.core.model)
    api(libs.androidx.compose.material.icons.extended)
    api(libs.haze)
    api(libs.haze.blur)
    implementation(libs.coil.compose)
}
