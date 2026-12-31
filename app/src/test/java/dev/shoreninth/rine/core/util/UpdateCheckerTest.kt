package dev.shoreninth.rine.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private val releases = "https://github.com/Eddyxyc/OenTap/releases"

    @Test fun comparesVersionNamesNumerically() {
        val body = """{"tag_name":"v0.0.14"}"""
        assertTrue(UpdateChecker.parseRelease(body, "0.0.9")!!.isNewer)
        assertFalse(UpdateChecker.parseRelease(body, "0.0.14")!!.isNewer)
        assertFalse(UpdateChecker.parseRelease(body, "0.1.0")!!.isNewer)
        assertTrue(UpdateChecker.parseRelease("""{"tag_name":"v1.0.0"}""", "0.9.99")!!.isNewer)
        assertNull(UpdateChecker.parseRelease("""{"tag_name":"nightly"}""", "0.0.14"))
    }

    @Test fun selectsPublishedApkAndReleaseNotes() {
        val apk = "$releases/download/v0.0.14/OenTap-0.0.14.apk"
        val body = """{"tag_name":"v0.0.14","body":"更新说明","assets":[
            {"browser_download_url":"$apk.sha256"}, {"browser_download_url":"$apk"}
        ]}"""
        val remote = requireNotNull(UpdateChecker.parseRelease(body, "0.0.13"))
        assertEquals(apk, remote.url)
        assertEquals("更新说明", remote.notes)
    }

    @Test fun checksThePublicReleaseRedirectWhenApiIsUnavailable() {
        val url = "$releases/tag/v0.0.15"
        val remote = requireNotNull(UpdateChecker.parseLatestRedirect(url, "0.0.14"))
        assertTrue(remote.isNewer)
        assertEquals(url, remote.url)
        assertFalse(UpdateChecker.parseLatestRedirect(url, "0.0.15")!!.isNewer)
        assertNull(UpdateChecker.parseLatestRedirect(null, "0.0.14"))
        assertNull(UpdateChecker.parseLatestRedirect("https://example.org/releases/tag/v9.9.9", "0.0.14"))
        assertNull(UpdateChecker.parseLatestRedirect("$releases/tag/v0.0.15-beta", "0.0.14"))
    }

    @Test fun fallsBackToReleaseWhenApkIsMissing() {
        val body = """{"tag_name":"v0.1.0","assets":[],"body":null}"""
        val remote = requireNotNull(UpdateChecker.parseRelease(body, "0.0.14"))
        assertTrue(remote.isNewer)
        assertEquals("$releases/tag/v0.1.0", remote.url)
        assertEquals("", remote.notes)
    }
}
