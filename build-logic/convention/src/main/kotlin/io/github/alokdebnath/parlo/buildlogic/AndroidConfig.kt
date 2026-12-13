package io.github.alokdebnath.parlo.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project

internal val JAVA_VERSION = JavaVersion.VERSION_17

private fun Project.configureCommon(extension: CommonExtension) = with(extension) {
    compileSdk {
        version = release(libs.version("compileSdk").toInt()) {
            minorApiLevel = libs.version("compileSdkMinor").toInt()
        }
    }
    defaultConfig.minSdk = libs.version("minSdk").toInt()
    compileOptions.sourceCompatibility = JAVA_VERSION
    compileOptions.targetCompatibility = JAVA_VERSION
}

internal fun Project.configureApplication(extension: ApplicationExtension) = with(extension) {
    configureCommon(this)
    defaultConfig {
        targetSdk = libs.version("targetSdk").toInt()
    }
    lint {
        abortOnError = true
        checkDependencies = true
        warningsAsErrors = false
    }
}

internal fun Project.configureLibrary(extension: LibraryExtension) = with(extension) {
    configureCommon(this)
    namespace = parloNamespace()
    // Only modules with keep rules for their users have the file.
    if (file("consumer-rules.pro").exists()) {
        defaultConfig.consumerProguardFiles("consumer-rules.pro")
    }
    lint {
        targetSdk = libs.version("targetSdk").toInt()
    }
    testOptions {
        targetSdk = libs.version("targetSdk").toInt()
        unitTests.isReturnDefaultValues = true
    }
}
