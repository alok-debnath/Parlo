package io.github.alokdebnath.parlo.buildlogic

import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.version(alias: String): String = findVersion(alias).get().requiredVersion

internal fun VersionCatalog.library(alias: String) = findLibrary(alias).get()

/** Namespace for a module path such as `:core:data` -> `io.github.alokdebnath.parlo.core.data`. */
internal fun Project.parloNamespace(): String = "io.github.alokdebnath.parlo" + path.replace(':', '.').replace('-', '_')
