plugins {
    alias(libs.plugins.parlo.android.library)
    alias(libs.plugins.parlo.hilt)
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.database)
    implementation(libs.kotlinx.coroutines.android)
}
