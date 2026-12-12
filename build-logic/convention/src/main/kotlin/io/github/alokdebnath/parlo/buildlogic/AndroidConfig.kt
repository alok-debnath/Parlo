package io.github.alokdebnath.parlo.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project

internal val JAVA_VERSION = JavaVersion.VERSION_17

internal fun Project.configureApplication(extension: ApplicationExtension) = with(extension) {
    compileSdk {
        version = release(libs.version("compileSdk").toInt()) {
            minorApiLevel = libs.version("compileSdkMinor").toInt()
        }
    }
    defaultConfig {
        minSdk = libs.version("minSdk").toInt()
        targetSdk = libs.version("targetSdk").toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JAVA_VERSION
        targetCompatibility = JAVA_VERSION
    }
    lint {
        abortOnError = true
        checkDependencies = true
        warningsAsErrors = false
    }
}

internal fun Project.configureLibrary(extension: LibraryExtension) = with(extension) {
    namespace = parloNamespace()
    compileSdk {
        version = release(libs.version("compileSdk").toInt()) {
            minorApiLevel = libs.version("compileSdkMinor").toInt()
        }
    }
    defaultConfig {
        minSdk = libs.version("minSdk").toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JAVA_VERSION
        targetCompatibility = JAVA_VERSION
    }
    lint {
        targetSdk = libs.version("targetSdk").toInt()
    }
    testOptions {
        targetSdk = libs.version("targetSdk").toInt()
        unitTests.isReturnDefaultValues = true
    }
}
