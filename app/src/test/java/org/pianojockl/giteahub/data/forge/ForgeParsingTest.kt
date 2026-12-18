package org.pianojockl.giteahub.data.forge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ForgeParsingTest {

    @Test
    fun parsesGithubCommit() {
        val json = forgeJson.parseToJsonElement(
            """
            {
              "sha": "abc123",
              "html_url": "https://github.com/o/r/commit/abc123",
              "commit": {
                "message": "Fix sorting\n\nLonger body",
                "author": {"name": "Alice", "date": "2026-12-18T10:00:00Z"},
                "committer": {"name": "Bob", "date": "2026-12-18T12:00:00Z"}
              }
            }
            """.trimIndent(),
        )
        val commit = parseCommitElement(json)
        assertNotNull(commit)
        assertEquals("abc123", commit!!.sha)
        assertEquals("Fix sorting", commit.title)
        assertEquals("Bob", commit.authorName)
        assertEquals(1_797_595_200_000L, commit.date)
    }

    @Test
    fun parsesGiteaCommitWithOffsetAndFallbackDate() {
        val json = forgeJson.parseToJsonElement(
            """
            {
              "sha": "def456",
              "created": "2026-12-18T13:00:00+01:00",
              "commit": {
                "message": "Gitea change",
                "author": {"name": "Alice", "date": "2026-12-18T12:00:00+01:00"}
              }
            }
            """.trimIndent(),
        )
        val commit = parseCommitElement(json)
        assertNotNull(commit)
        assertEquals("Gitea change", commit!!.title)
        assertEquals("Alice", commit.authorName)
        // Author date 12:00+01:00 is 11:00 UTC; committer is absent, so created is not used.
        assertEquals(1_797_591_600_000L, commit.date)
    }

    @Test
    fun parsesStarredRepositories() {
        val json = forgeJson.parseToJsonElement(
            """{"owner": {"login": "owner"}, "name": "repo", "description": "Hello", "html_url": "https://x/owner/repo"}""",
        )
        val repo = parseRepoSummary(json)
        assertEquals("owner", repo?.owner)
        assertEquals("repo", repo?.repo)
        assertEquals("Hello", repo?.description)
    }

    @Test
    fun parsesDateFormats() {
        assertEquals(0L, parseDate("") ?: 0L)
        assertEquals(1_797_595_200_000L, parseDate("2026-12-18T12:00:00Z"))
    }
}
