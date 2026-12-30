package com.openmusic.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `isNewerVersion compares semantic version segments accurately`() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.0", "v1.0.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.0", "1.1"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.2", "1.10"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.9.9", "2.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.1", "v1.0.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.0", "invalid"))
    }

    @Test
    fun `parseReleaseResponse prefers signed apk asset and reports update`() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "name": "v1.1.0",
              "body": "Bug fixes and polish",
              "html_url": "https://github.com/Anurag-996/OpenMusic/releases/tag/v1.1.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "OpenMusic-v1.1.0-unsigned.apk",
                  "size": 1000,
                  "browser_download_url": "https://example.com/unsigned.apk"
                },
                {
                  "name": "OpenMusic-v1.1.0.apk",
                  "size": 3271237,
                  "browser_download_url": "https://example.com/OpenMusic-v1.1.0.apk"
                }
              ],
              "extra_ignored_field": true
            }
        """.trimIndent()

        val result = AppUpdateChecker.parseReleaseResponse("1.0", json)
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val info = (result as UpdateCheckResult.UpdateAvailable).info
        assertEquals("1.1.0", info.versionName)
        assertEquals("https://example.com/OpenMusic-v1.1.0.apk", info.downloadUrl)
        assertEquals(3271237L, info.apkSizeBytes)
        assertEquals("Bug fixes and polish", info.notes)
    }

    @Test
    fun `parseReleaseResponse falls back to release page when no apk asset exists`() {
        val json = """
            {
              "tag_name": "v1.0.1",
              "html_url": "https://github.com/Anurag-996/OpenMusic/releases/tag/v1.0.1",
              "assets": []
            }
        """.trimIndent()

        val result = AppUpdateChecker.parseReleaseResponse("1.0", json)
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val info = (result as UpdateCheckResult.UpdateAvailable).info
        assertEquals("https://github.com/Anurag-996/OpenMusic/releases/tag/v1.0.1", info.downloadUrl)
        assertEquals(null, info.apkSizeBytes)
    }

    @Test
    fun `parseReleaseResponse returns UpToDate when release matches current version`() {
        val json = """
            {
              "tag_name": "v1.0",
              "html_url": "https://github.com/Anurag-996/OpenMusic/releases/tag/v1.0",
              "assets": []
            }
        """.trimIndent()

        val result = AppUpdateChecker.parseReleaseResponse("1.0", json)
        assertTrue(result is UpdateCheckResult.UpToDate)
    }
}
