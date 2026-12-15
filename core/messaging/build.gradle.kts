plugins {
    alias(libs.plugins.parlo.android.library)
    alias(libs.plugins.parlo.hilt)
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.data)
    implementation(projects.core.mms)
    implementation(projects.core.database)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime)
}
