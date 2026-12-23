package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialParsingTest {

    private fun obj(text: String): JsonObject =
        forgeJson.parseToJsonElement(text.trimIndent()) as JsonObject

    @Test
    fun parsesGitHubNotificationWithWebUrl() {
        val item = parseGitHubNotification(
            obj(
                """
                {
                  "id": "123",
                  "unread": true,
                  "reason": "mention",
                  "updated_at": "2026-12-18T12:00:00Z",
                  "subject": {
                    "title": "Fix the bug",
                    "type": "PullRequest",
                    "url": "https://api.github.com/repos/owner/repo/pulls/42"
                  },
                  "repository": {
                    "full_name": "owner/repo",
                    "html_url": "https://github.com/owner/repo"
                  }
                }
                """,
            ),
        )
        assertNotNull(item)
        assertEquals("123", item!!.id)
        assertEquals("Fix the bug", item.title)
        assertEquals("PullRequest", item.type)
        assertEquals("owner/repo", item.repository)
        assertEquals("https://github.com/owner/repo/pull/42", item.htmlUrl)
        assertTrue(item.unread)
        assertEquals("mention", item.reason)
        assertEquals(1_797_595_200_000L, item.updatedAt)
    }

    @Test
    fun parsesGiteaNotification() {
        val item = parseGiteaNotification(
            obj(
                """
                {
                  "id": 77,
                  "unread": false,
                  "updated_at": "2026-12-18T12:00:00Z",
                  "subject": {
                    "title": "Release 2.0",
                    "type": "Release",
                    "html_url": "https://gitea.test/owner/repo/releases/tag/v2",
                    "state": "open"
                  },
                  "repository": {
                    "full_name": "owner/repo",
                    "html_url": "https://gitea.test/owner/repo"
                  }
                }
                """,
            ),
        )
        assertNotNull(item)
        assertEquals("77", item!!.id)
        assertEquals("Release 2.0", item.title)
        assertEquals("https://gitea.test/owner/repo/releases/tag/v2", item.htmlUrl)
        assertEquals("owner/repo", item.repository)
        assertFalse(item.unread)
    }

    @Test
    fun parsesProfiles() {
        val github = parseGitHubUserProfile(
            obj(
                """
                {
                  "login": "octo",
                  "name": "Octo Cat",
                  "avatar_url": "https://avatars/octo",
                  "html_url": "https://github.com/octo",
                  "bio": "Maker",
                  "location": "Internet",
                  "company": "Octo",
                  "blog": "https://octo.example",
                  "followers": 10,
                  "following": 2,
                  "public_repos": 5,
                  "type": "Organization"
                }
                """,
            ),
        )
        assertEquals("octo", github.login)
        assertEquals("Octo Cat", github.displayName)
        assertEquals(10L, github.followers)
        assertEquals(5L, github.publicRepos)
        assertTrue(github.isOrganization)

        val gitea = parseGiteaUserProfile(
            obj(
                """
                {
                  "login": "alice",
                  "full_name": "Alice",
                  "avatar_url": "https://gitea/avatars/alice",
                  "html_url": "https://gitea/alice",
                  "description": "Dev",
                  "location": "Berlin",
                  "website": "https://alice.example",
                  "followers_count": 4,
                  "following_count": 1
                }
                """,
            ),
            organization = false,
        )
        assertEquals("alice", gitea.login)
        assertEquals("Dev", gitea.bio)
        assertEquals("https://alice.example", gitea.blog)
        assertEquals(4L, gitea.followers)
        assertFalse(gitea.isOrganization)
    }
}
