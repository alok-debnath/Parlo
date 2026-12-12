plugins {
    alias(libs.plugins.parlo.android.library)
    alias(libs.plugins.parlo.hilt)
}

dependencies {
    api(projects.core.model)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
}
