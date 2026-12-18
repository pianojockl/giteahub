package org.pianojockl.giteahub.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.pianojockl.giteahub.data.model.Account
import org.pianojockl.giteahub.data.model.ForgeKind

class RepoUrlParserTest {

    @Test
    fun parsesGithubUrls() {
        val parsed = RepoUrlParser.parse("https://github.com/pianojockl/photoz")
        assertEquals(ForgeKind.GITHUB, parsed.kind)
        assertEquals("pianojockl", parsed.owner)
        assertEquals("photoz", parsed.repo)
        assertEquals("https://github.com", parsed.serverUrl)

        val withSuffix = RepoUrlParser.parse("https://github.com/pianojockl/photoz.git")
        assertEquals("photoz", withSuffix.repo)

        val deepLink = RepoUrlParser.parse("https://www.github.com/a/b/tree/main/src")
        assertEquals("a", deepLink.owner)
        assertEquals("b", deepLink.repo)
    }

    @Test
    fun parsesPublicGiteaUrl() {
        val parsed = RepoUrlParser.parse("https://gitea.example.com:3000/someone/project/")
        assertEquals(ForgeKind.GITEA, parsed.kind)
        assertEquals("https://gitea.example.com:3000", parsed.serverUrl)
        assertEquals("someone", parsed.owner)
        assertEquals("project", parsed.repo)
    }

    @Test
    fun supportsGiteaSubPathAndShorthandWithAccount() {
        val account = Account(
            id = 1,
            kind = ForgeKind.GITEA,
            serverUrl = "https://example.com/gitea",
            username = "me",
        )
        val fromUrl = RepoUrlParser.parse("https://example.com/gitea/owner/repo/src/branch/main", account)
        assertEquals("https://example.com/gitea", fromUrl.serverUrl)
        assertEquals("owner", fromUrl.owner)
        assertEquals("repo", fromUrl.repo)

        val shorthand = RepoUrlParser.parse("owner/repo", account)
        assertEquals("owner", shorthand.owner)
        assertEquals("repo", shorthand.repo)
    }

    @Test
    fun rejectsMismatchedAccountHost() {
        val account = Account(1, ForgeKind.GITEA, "https://gitea.example.org", "me")
        assertThrows(IllegalArgumentException::class.java) {
            RepoUrlParser.parse("https://github.com/a/b", account)
        }
    }

    @Test
    fun rejectsNonRepositoryUrls() {
        assertThrows(IllegalArgumentException::class.java) { RepoUrlParser.parse("") }
        assertThrows(IllegalArgumentException::class.java) { RepoUrlParser.parse("https://github.com/only-owner") }
        assertThrows(IllegalArgumentException::class.java) { RepoUrlParser.parse("ftp://github.com/a/b") }
        assertThrows(IllegalArgumentException::class.java) { RepoUrlParser.parse("http://gitea.example.com/owner/repo") }
        assertThrows(IllegalArgumentException::class.java) {
            val account = Account(1, ForgeKind.GITEA, "https://example.com/gitea", "me")
            RepoUrlParser.parse("https://example.com/owner/repo", account)
        }
    }
}
