package com.shiny.music.shinymusic.updater

import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShinyUpdaterTest {
    @Test
    fun `only a release newer than the installed version is available`() {
        assertTrue(isNewerVersion("v1.2.5", "1.2.4"))
        assertFalse(isNewerVersion("v1.2.3", "1.2.4"))
    }

    @Test
    fun `v1 3 3 is available to v1 2 8 and current installs`() {
        assertTrue(isNewerVersion("v1.3.3", "1.2.8"))
        assertTrue(isNewerVersion("v1.3.3", "1.3.2"))
        assertFalse(isNewerVersion("v1.3.3", "1.3.3"))
    }

    @Test
    fun `a release tag with a v prefix matches the installed version`() {
        assertFalse(isNewerVersion("v1.2.4", "1.2.4"))
        assertFalse(isNewerVersion("1.2.4", "v1.2.4"))
    }

    @Test
    fun `a stable release supersedes a beta with the same version`() {
        assertTrue(isNewerVersion("v1.2.4", "b1.2.4"))
    }

    @Test
    fun `GitHub requests include the required API headers`() {
        val connection = RecordingConnection()
        configureGitHubConnection(connection)

        assertEquals("application/vnd.github+json", connection.requestHeaders["Accept"])
        assertEquals("2022-11-28", connection.requestHeaders["X-GitHub-Api-Version"])
        assertEquals("Shiny-Updater", connection.requestHeaders["User-Agent"])
    }

    @Test
    fun theDotOnlyShowsForAVersionNewerThanTheInstalledOne() {
        assertEquals("v1.4.1", pendingUpdate("v1.4.1", "1.4.0"))
        assertEquals(null, pendingUpdate("v1.4.0", "1.4.0"))
        assertEquals(null, pendingUpdate("v1.3.3", "1.4.0"))
        assertEquals(null, pendingUpdate(null, "1.4.0"))
    }

    @Test
    fun anOldDownloadIsNeverInstalledAsTheNewUpdate() {
        assertFalse(installsUpdate("v1.4.1", "1.4.0", "1.4.0"))
        assertFalse(installsUpdate("v1.4.1", "1.3.3", "1.4.0"))
        assertFalse(installsUpdate("v1.4.1", null, "1.4.0"))
        assertFalse(installsUpdate(null, "1.4.1", "1.4.0"))
        assertFalse(installsUpdate("v1.4.2", "1.4.1", "1.4.0"))
        assertTrue(installsUpdate("v1.4.1", "1.4.1", "1.4.0"))
    }

    @Test
    fun theReleasePageGivesTheSameFileWhenTheApiIsBusy() {
        val html = """
            <a href="/lastdaytheOG/Shiny/releases/download/v1.3.3/ShinyMusic-v1.3.3.apk" rel="nofollow">
            <clipboard-copy value="sha256:5bb2"></clipboard-copy>
            <span style="white-space: nowrap;" class="color-fg-muted">56.4 MB</span>
            <relative-time datetime="2026-12-18T15:50:33Z">x</relative-time>
            <a href="/lastdaytheOG/Shiny/releases/download/v1.3.3/notes.sha256" rel="nofollow">
            <span class="color-fg-muted">120 Bytes</span>
            <a href="/lastdaytheOG/Shiny/archive/refs/tags/v1.3.3.zip">
        """
        val files = releaseFiles(html)
        assertEquals(listOf("ShinyMusic-v1.3.3.apk", "notes.sha256"), files.map { it.name })
        assertEquals("https://github.com/lastdaytheOG/Shiny/releases/download/v1.3.3/ShinyMusic-v1.3.3.apk", files[0].url)
        assertEquals("56.4", String.format(java.util.Locale.US, "%.1f", files[0].bytes / (1024.0 * 1024.0)))
        assertEquals(120L, files[1].bytes)
        assertEquals("2026-12-18T15:50:33Z", releaseDate(html))
        assertEquals("v1.4.0", releaseTag("https://github.com/lastdaytheOG/Shiny/releases/tag/v1.4.0"))
        assertEquals(null, releaseTag("https://github.com/login"))
        assertEquals(null, releaseTag(null))
    }

    private class RecordingConnection : HttpURLConnection(URL("http://localhost")) {
        val requestHeaders = mutableMapOf<String, String>()

        override fun setRequestProperty(key: String, value: String) {
            requestHeaders[key] = value
        }

        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy(): Boolean = false
    }
}
