package io.github.alokdebnath.parlo.core.updater

import io.github.alokdebnath.parlo.core.data.updates.AppUpdate
import io.github.alokdebnath.parlo.core.data.updates.PARLO_RELEASES_URL
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The parts of GitHub's "latest release" answer the updater reads. */
@Serializable
internal data class GitHubRelease(
    @SerialName("tag_name") val tag: String,
    @SerialName("html_url") val pageUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
) {
    /** The tag without its "v": "v0.2.0" is version "0.2.0". */
    val version: String get() = tag.removePrefix("v")
}

@Serializable
internal data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url") val url: String,
    val size: Long = 0,
)

/** A release newer than the installed Parlo, with the APK to download. */
internal data class ReleaseOffer(val version: String, val notesUrl: String, val apkUrl: String, val apkSize: Long) {
    fun toUpdate() = AppUpdate(version, notesUrl)
}

private val json = Json { ignoreUnknownKeys = true }

/** The release in GitHub's JSON [body]; null if it isn't one. */
internal fun parseRelease(body: String): GitHubRelease? = try {
    json.decodeFromString<GitHubRelease>(body)
} catch (_: IllegalArgumentException) {
    // SerializationException is an IllegalArgumentException.
    null
}

/** The release as compact JSON, for caching: only the fields above. */
internal fun GitHubRelease.toJson(): String = json.encodeToString(GitHubRelease.serializer(), this)

/** The APK the release workflow attaches, `parlo-<version>.apk`; only over HTTPS. */
internal fun GitHubRelease.apk(): GitHubAsset? =
    assets.firstOrNull { it.name == "parlo-$version.apk" && it.url.startsWith("https://") }

/**
 * What [release] offers over the installed [installedVersion]: null when it is a draft or a
 * pre-release, has no APK, or is not newer.
 */
internal fun offerFrom(release: GitHubRelease?, installedVersion: String): ReleaseOffer? {
    if (release == null || release.draft || release.prerelease) return null
    // The version names the downloaded file, so it may only hold plain version characters.
    if (!release.version.matches(SAFE_VERSION)) return null
    val apk = release.apk() ?: return null
    if (!isNewer(release.version, installedVersion)) return null
    // Only Parlo's own release pages open from "What's new".
    val notes = release.pageUrl.takeIf { it.startsWith("$PARLO_RELEASES_URL/") } ?: PARLO_RELEASES_URL
    return ReleaseOffer(release.version, notes, apk.url, apk.size)
}

/** Whether [candidate] is a newer version than [installed]; false if either can't be read. */
internal fun isNewer(candidate: String, installed: String): Boolean {
    val new = Version.parse(candidate) ?: return false
    // The debug build's versionNameSuffix is not part of the version.
    val current = Version.parse(installed.removeSuffix(DEBUG_SUFFIX)) ?: return false
    return new > current
}

private const val DEBUG_SUFFIX = "-debug"

private val SAFE_VERSION = Regex("[0-9A-Za-z.-]+")

/**
 * A semantic version: "1.2.3", "1.2" (= 1.2.0), "v1.2.3", "1.3.0-beta.2". Pre-releases come
 * before their release, and build metadata ("+abc") is ignored, as semver.org says.
 */
internal data class Version(val numbers: List<Int>, val preRelease: List<String>) : Comparable<Version> {
    override fun compareTo(other: Version): Int {
        for (i in 0 until maxOf(numbers.size, other.numbers.size)) {
            val diff = numbers.getOrElse(i) { 0 }.compareTo(other.numbers.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return comparePreRelease(preRelease, other.preRelease)
    }

    companion object {
        fun parse(text: String): Version? {
            val plain = text.trim().removePrefix("v").removePrefix("V").substringBefore('+')
            val core = plain.substringBefore('-')
            val numbers = core.split('.').map { part -> part.toIntOrNull()?.takeIf { it >= 0 } ?: return null }
            if (numbers.size !in 1..3) return null
            val pre = if ('-' in plain) plain.substringAfter('-').split('.') else emptyList()
            if (pre.any { it.isEmpty() }) return null
            return Version(numbers, pre)
        }
    }
}

private fun comparePreRelease(a: List<String>, b: List<String>): Int {
    // No pre-release ranks above any pre-release.
    if (a.isEmpty() || b.isEmpty()) {
        return when {
            a.isEmpty() && b.isEmpty() -> 0
            a.isEmpty() -> 1
            else -> -1
        }
    }
    for (i in 0 until minOf(a.size, b.size)) {
        val x = a[i]
        val y = b[i]
        val xn = x.toIntOrNull()
        val yn = y.toIntOrNull()
        val diff = when {
            xn != null && yn != null -> xn.compareTo(yn)

            // Numbers rank below words.
            xn != null -> -1

            yn != null -> 1

            else -> x.compareTo(y)
        }
        if (diff != 0) return diff
    }
    return a.size.compareTo(b.size)
}
