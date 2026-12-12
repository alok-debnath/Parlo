plugins {
    alias(libs.plugins.parlo.android.library)
    alias(libs.plugins.parlo.hilt)
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.database)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
}
