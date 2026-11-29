package com.puremail.app.data.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GithubUpdateCheckerTest {

    @Test
    fun `isNewerVersion compares semantic versions accurately`() {
        assertTrue(GithubUpdateChecker.isNewerVersion("1.10.0", "1.9.0"))
        assertTrue(GithubUpdateChecker.isNewerVersion("2.0.0", "1.9.9"))
        assertTrue(GithubUpdateChecker.isNewerVersion("1.9.1", "1.9.0"))
        assertFalse(GithubUpdateChecker.isNewerVersion("1.9.0", "1.9.0"))
        assertFalse(GithubUpdateChecker.isNewerVersion("1.8.0", "1.9.0"))
    }
}
