package xyz.x91m0n.volttrack

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.network.GitHubUpdateChecker

class GitHubUpdateCheckerTest {

    @Test
    fun comparesSemanticVersionTagsCorrectly() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.5.0", "1.4.0"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.10.0", "1.9.0"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("2.0", "1.9.9"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.5.1-beta", "1.5.0"))

        assertFalse(GitHubUpdateChecker.isNewerVersion("v1.5.0", "1.5.0"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v1.4.9", "1.5.0"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("1.2", "1.2.0"))
    }
}
