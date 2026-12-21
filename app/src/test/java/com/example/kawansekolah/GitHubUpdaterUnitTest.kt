package com.example.kawansekolah

import com.example.kawansekolah.utils.GitHubUpdater
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdaterUnitTest {

    @Test
    fun `testIsVersionNewer compares version strings correctly`() {
        // Remote is newer
        assertTrue(GitHubUpdater.isVersionNewer("2.0.3", "v2.0.4"))
        assertTrue(GitHubUpdater.isVersionNewer("2.0.3", "2.1.0"))
        assertTrue(GitHubUpdater.isVersionNewer("2.0.3", "3.0.0"))
        assertTrue(GitHubUpdater.isVersionNewer("2.0.3-debug", "v2.0.4"))

        // Remote is same or older
        assertFalse(GitHubUpdater.isVersionNewer("2.0.3", "v2.0.3"))
        assertFalse(GitHubUpdater.isVersionNewer("2.0.3", "v2.0.2"))
        assertFalse(GitHubUpdater.isVersionNewer("2.0.3", "1.9.9"))
    }
}
