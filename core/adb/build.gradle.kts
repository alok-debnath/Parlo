plugins {
    alias(libs.plugins.parlo.android.library)
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)
    // TLS 1.3 with RFC 5705 keying material, which wireless-debugging pairing needs; the
    // platform's copy hides that API.
    implementation(libs.conscrypt.android)
    implementation(libs.spake2.android)
}
