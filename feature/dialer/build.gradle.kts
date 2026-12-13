plugins {
    alias(libs.plugins.parlo.android.feature)
}

dependencies {
    implementation(projects.core.telecom)
    implementation(libs.androidx.core.ktx)
    implementation(libs.libphonenumber)
}
