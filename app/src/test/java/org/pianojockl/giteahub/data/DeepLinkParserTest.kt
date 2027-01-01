package org.pianojockl.giteahub.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLinkParserTest {

    @Test
    fun extractsUrlFromSharedText() {
        assertEquals(
            "https://github.com/owner/repo/issues/5",
            DeepLinkParser.extractUrlFromSharedText("Check this out https://github.com/owner/repo/issues/5)."),
        )
        assertNull(DeepLinkParser.extractUrlFromSharedText("no link here"))
    }

    @Test
    fun parsesGithubIssuePullCommitAndFileLinks() {
        val issue = DeepLinkParser.parse("https://github.com/owner/repo/issues/12#issuecomment-1")
        assertEquals("owner", issue?.repository?.owner)
        assertEquals("repo", issue?.repository?.repo)
        assertEquals(DeepLinkDestination.Issue(12), issue?.destination)

        val pull = DeepLinkParser.parse("https://github.com/owner/repo/pull/7/files")
        assertEquals(DeepLinkDestination.PullRequest(7), pull?.destination)

        val commit = DeepLinkParser.parse("https://github.com/owner/repo/commit/abc123")
        assertEquals(DeepLinkDestination.Commit("abc123"), commit?.destination)

        val file = DeepLinkParser.parse("https://github.com/owner/repo/blob/main/docs/Read%20me.md")
        assertEquals(DeepLinkDestination.File("main", "docs/Read me.md"), file?.destination)
    }

    @Test
    fun parsesGiteaFileAndReleasesLinks() {
        val file = DeepLinkParser.parse("https://gitea.example.com/owner/repo/src/branch/main/src/App.kt")
        assertEquals(DeepLinkDestination.File("main", "src/App.kt"), file?.destination)

        val releases = DeepLinkParser.parse("https://gitea.example.com/owner/repo/releases/tag/v1.0")
        assertEquals(DeepLinkDestination.Releases, releases?.destination)

        val repo = DeepLinkParser.parse("https://github.com/owner/repo/")
        assertEquals(DeepLinkDestination.Repository, repo?.destination)
    }

    @Test
    fun rejectsNonRepositoryUrls() {
        assertNull(DeepLinkParser.parse("https://github.com/onlyowner"))
        assertNull(DeepLinkParser.parse("not a url"))
        assertTrue(DeepLinkParser.parse("https://github.com/a/b/issues")?.destination == DeepLinkDestination.Issues)
    }
}
