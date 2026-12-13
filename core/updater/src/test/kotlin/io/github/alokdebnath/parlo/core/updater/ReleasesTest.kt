package io.github.alokdebnath.parlo.core.updater

import io.github.alokdebnath.parlo.core.data.updates.PARLO_RELEASES_URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {
    @Test
    fun `newer versions are newer`() {
        assertTrue(isNewer("0.2.0", "0.1.0"))
        assertTrue(isNewer("v0.1.1", "0.1.0"))
        assertTrue(isNewer("1.0.0", "0.99.99"))
        assertTrue(isNewer("0.10.0", "0.9.0"))
        assertTrue(isNewer("0.2", "0.1.9"))
    }

    @Test
    fun `same or older versions are not newer`() {
        assertFalse(isNewer("0.1.0", "0.1.0"))
        assertFalse(isNewer("0.1", "0.1.0"))
        assertFalse(isNewer("0.0.9", "0.1.0"))
        assertFalse(isNewer("0.1.0+build.7", "0.1.0"))
    }

    @Test
    fun `the debug suffix is not a pre-release`() {
        assertFalse(isNewer("0.1.0", "0.1.0-debug"))
        assertTrue(isNewer("0.1.1", "0.1.0-debug"))
    }

    @Test
    fun `pre-releases order as semver says`() {
        assertTrue(isNewer("1.0.0", "1.0.0-rc.1"))
        assertFalse(isNewer("1.0.0-rc.1", "1.0.0"))
        assertTrue(isNewer("1.0.0-beta.11", "1.0.0-beta.2"))
        assertTrue(isNewer("1.0.0-beta", "1.0.0-alpha.1"))
        assertTrue(isNewer("1.0.0-alpha.beta", "1.0.0-alpha.1"))
        assertTrue(isNewer("1.0.0-alpha.1", "1.0.0-alpha"))
    }

    @Test
    fun `unreadable versions are never newer`() {
        assertFalse(isNewer("latest", "0.1.0"))
        assertFalse(isNewer("1.2.3.4", "0.1.0"))
        assertFalse(isNewer("0.2.0", ""))
        assertFalse(isNewer("1.0.0-", "0.1.0"))
        assertNull(Version.parse("1..0"))
    }

    @Test
    fun `parses GitHub's latest release answer`() {
        val release = parseRelease(RELEASE_JSON)!!
        assertEquals("v0.2.0", release.tag)
        assertEquals("0.2.0", release.version)
        assertEquals("$PARLO_RELEASES_URL/tag/v0.2.0", release.pageUrl)
        assertEquals(2, release.assets.size)
        assertEquals(12_345L, release.assets.first().size)
    }

    @Test
    fun `an answer that is not a release reads as none`() {
        assertNull(parseRelease("""{"message":"Not Found","status":"404"}"""))
        assertNull(parseRelease("not json"))
    }

    @Test
    fun `caching keeps what the updater needs`() {
        val release = parseRelease(RELEASE_JSON)!!
        assertEquals(release, parseRelease(release.toJson()))
    }

    @Test
    fun `picks the versioned APK, not the play bundle`() {
        val apk = parseRelease(RELEASE_JSON)!!.apk()!!
        assertEquals("parlo-0.2.0.apk", apk.name)
        assertEquals("https://github.com/alok-debnath/Parlo/releases/download/v0.2.0/parlo-0.2.0.apk", apk.url)
    }

    @Test
    fun `no APK of the release's own version means no offer`() {
        val release = GitHubRelease(
            tag = "v0.2.0",
            assets = listOf(
                GitHubAsset("parlo-0.1.0.apk", "https://example.com/a.apk"),
                GitHubAsset("app.apk", "https://x/b"),
            ),
        )
        assertNull(release.apk())
        assertNull(offerFrom(release, "0.1.0"))
    }

    @Test
    fun `an APK over plain HTTP is not picked`() {
        val release = GitHubRelease(tag = "v0.2.0", assets = listOf(GitHubAsset("parlo-0.2.0.apk", "http://x/a.apk")))
        assertNull(release.apk())
    }

    @Test
    fun `offers a newer release with its notes and APK`() {
        val offer = offerFrom(parseRelease(RELEASE_JSON), "0.1.0")!!
        assertEquals("0.2.0", offer.version)
        assertEquals("$PARLO_RELEASES_URL/tag/v0.2.0", offer.notesUrl)
        assertEquals(12_345L, offer.apkSize)
    }

    @Test
    fun `offers nothing that is not newer, a draft or a pre-release`() {
        val release = parseRelease(RELEASE_JSON)!!
        assertNull(offerFrom(release, "0.2.0"))
        assertNull(offerFrom(release.copy(draft = true), "0.1.0"))
        assertNull(offerFrom(release.copy(prerelease = true), "0.1.0"))
        assertNull(offerFrom(null, "0.1.0"))
    }

    @Test
    fun `release notes only open Parlo's own pages`() {
        val release = parseRelease(RELEASE_JSON)!!.copy(pageUrl = "https://evil.example/notes")
        assertEquals(PARLO_RELEASES_URL, offerFrom(release, "0.1.0")!!.notesUrl)
    }

    @Test
    fun `a check on start is due after a day`() {
        val day = 24L * 60 * 60 * 1000
        assertTrue(checkDue(lastCheckMillis = 0, nowMillis = day))
        assertFalse(checkDue(lastCheckMillis = day, nowMillis = day + day - 1))
        assertTrue(checkDue(lastCheckMillis = day, nowMillis = day + day))
        // The clock went back.
        assertTrue(checkDue(lastCheckMillis = day * 10, nowMillis = day))
    }

    @Test
    fun `a tag that isn't a plain version is not offered`() {
        val release = GitHubRelease(
            tag = "v1.0.0-a/b",
            pageUrl = "$PARLO_RELEASES_URL/tag/x",
            assets = listOf(GitHubAsset("parlo-1.0.0-a/b.apk", "https://github.com/x.apk")),
        )
        assertNull(offerFrom(release, "0.1.0"))
    }

    private companion object {
        val RELEASE_JSON = """
            {
              "url": "https://api.github.com/repos/alok-debnath/Parlo/releases/1",
              "html_url": "https://github.com/alok-debnath/Parlo/releases/tag/v0.2.0",
              "tag_name": "v0.2.0",
              "name": "Parlo 0.2.0",
              "draft": false,
              "prerelease": false,
              "body": "What's new",
              "author": { "login": "someone" },
              "assets": [
                {
                  "name": "parlo-0.2.0.apk",
                  "size": 12345,
                  "content_type": "application/vnd.android.package-archive",
                  "browser_download_url": "https://github.com/alok-debnath/Parlo/releases/download/v0.2.0/parlo-0.2.0.apk"
                },
                {
                  "name": "parlo-play-0.2.0.aab",
                  "size": 999,
                  "browser_download_url": "https://github.com/alok-debnath/Parlo/releases/download/v0.2.0/parlo-play-0.2.0.aab"
                }
              ]
            }
        """.trimIndent()
    }
}
