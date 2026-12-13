plugins {
    alias(libs.plugins.parlo.android.library)
    alias(libs.plugins.parlo.android.compose)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    api(projects.core.model)
    api(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.coil.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
