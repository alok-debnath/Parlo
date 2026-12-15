plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.spotless)
}

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**", ".claude/**")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("**/*.kts")
        targetExclude("**/build/**", ".claude/**")
        ktlint(libs.versions.ktlint.get())
    }
    format("misc") {
        target("**/*.md", "**/*.xml", "**/*.toml", ".gitignore", ".editorconfig")
        targetExclude("**/build/**", "**/schemas/**", ".claude/**")
        trimTrailingWhitespace()
        endWithNewline()
    }
}

// Points git at the tracked hooks in .githooks. Runs with every app build, so a fresh clone
// gets the hooks on its first build.
tasks.register<Exec>("installGitHooks") {
    description = "Uses the git hooks in .githooks for this clone."
    group = "git hooks"
    val gitDir = layout.projectDirectory.dir(".git").asFile
    onlyIf { gitDir.exists() }
    commandLine("git", "config", "core.hooksPath", ".githooks")
}
