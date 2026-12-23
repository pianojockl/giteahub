package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManageParsingTest {

    private fun obj(text: String): JsonObject =
        forgeJson.parseToJsonElement(text.trimIndent()) as JsonObject

    @Test
    fun parsesExtendedGitHubRepoSummary() {
        val repo = parseRepoSummary(
            obj(
                """
                {
                  "owner": {"login": "octo"},
                  "name": "demo",
                  "description": "A demo",
                  "html_url": "https://github.com/octo/demo",
                  "default_branch": "trunk",
                  "stargazers_count": 12,
                  "forks_count": 3,
                  "private": true,
                  "archived": true,
                  "fork": true,
                  "template": true,
                  "topics": ["android", "kotlin"],
                  "language": "Kotlin",
                  "pushed_at": "2026-12-18T12:00:00Z"
                }
                """,
            ),
        )
        assertNotNull(repo)
        assertEquals("trunk", repo!!.defaultBranch)
        assertEquals(12L, repo.stars)
        assertEquals(3L, repo.forks)
        assertTrue(repo.isPrivate)
        assertTrue(repo.isArchived)
        assertTrue(repo.isFork)
        assertTrue(repo.isTemplate)
        assertEquals(listOf("android", "kotlin"), repo.topics)
        assertEquals("Kotlin", repo.language)
        assertEquals(1_797_595_200_000L, repo.updatedAt)
    }

    @Test
    fun parsesGiteaRepoSummaryStarsFallbackAndDefaults() {
        val repo = parseRepoSummary(
            obj("""{"owner": {"username": "alice"}, "name": "r", "stars_count": 7, "updated_at": "2026-12-18T12:00:00Z"}"""),
        )
        assertNotNull(repo)
        assertEquals("alice", repo!!.owner)
        assertEquals("main", repo.defaultBranch)
        assertEquals(7L, repo.stars)
        assertEquals(0L, repo.forks)
        assertFalse(repo.isPrivate)
        assertTrue(repo.topics.isEmpty())
        assertNull(repo.language)
    }

    @Test
    fun parsesIssueAndRecognisesPullRequests() {
        val issue = parseIssueSummary(
            obj(
                """
                {
                  "number": 9,
                  "title": "Crash",
                  "state": "open",
                  "user": {"username": "bob"},
                  "updated_at": "2026-12-18T12:00:00Z",
                  "html_url": "https://gitea.example/o/r/issues/9",
                  "comments": 2,
                  "labels": [{"name": "bug"}],
                  "body": "Details here"
                }
                """,
            ),
            repository = "o/r",
        )
        assertEquals(9L, issue.number)
        assertEquals("bob", issue.author)
        assertEquals("o/r", issue.repository)
        assertEquals(2, issue.commentCount)
        assertFalse(issue.isPullRequest)

        val pr = parseIssueSummary(obj("""{"number": 10, "title": "PR", "pull_request": {}}"""))
        assertTrue(pr.isPullRequest)
        assertEquals(null, pr.authorAvatarUrl)

        val detail = parseIssueDetail(
            obj("""{"number": 9, "title": "Crash", "body": "Details here", "labels": [{"name": "bug"}], "created_at": "2026-12-18T12:00:00Z"}"""),
        )
        assertEquals("Details here", detail.body)
        assertEquals(listOf("bug"), detail.labels)
        assertEquals(1_797_595_200_000L, detail.createdAt)
    }

    @Test
    fun parsesGiteaPullRequestDetailAndComment() {
        val detail = parsePullRequestDetail(
            obj(
                """
                {
                  "number": 4,
                  "title": "Add feature",
                  "state": "closed",
                  "user": {"login": "carol"},
                  "created_at": "2026-12-18T12:00:00Z",
                  "html_url": "https://gitea.example/o/r/pulls/4",
                  "head": {"ref": "feature", "sha": "headsha"},
                  "base": {"ref": "main", "sha": "basesha"},
                  "body": "Description",
                  "merged": true,
                  "mergeable": false,
                  "additions": 10,
                  "deletions": 2,
                  "changed_files": 3,
                  "commits": 2
                }
                """,
            ),
        )
        assertEquals("feature", detail.summary.headRef)
        assertEquals("main", detail.summary.baseRef)
        assertEquals("headsha", detail.headSha)
        assertEquals("basesha", detail.baseSha)
        assertTrue(detail.merged)
        assertEquals(false, detail.mergeable)
        assertEquals(10L, detail.additions)
        assertEquals(2L, detail.deletions)
        assertEquals(3L, detail.changedFiles)
        assertEquals(2L, detail.commitsCount)

        val comment = parseIssueComment(
            obj("""{"user": {"login": "dave", "avatar_url": "https://avatars/dave"}, "body": "Thanks", "created_at": "2026-12-18T12:00:00Z"}"""),
        )
        assertEquals("dave", comment.author)
        assertEquals("Thanks", comment.body)
        assertEquals("https://avatars/dave", comment.authorAvatarUrl)
    }

    @Test
    fun parsesCommitStatusAndRepositoryDetails() {
        val status = parseCommitStatus(
            obj(
                """
                {
                  "state": "failure",
                  "statuses": [
                    {"context": "ci/build", "description": "Tests failed", "state": "failure", "target_url": "https://ci/1"}
                  ]
                }
                """,
            ),
        )
        assertEquals("failure", status.state)
        assertEquals(1, status.statuses.size)
        assertEquals("ci/build", status.statuses.first().context)
        assertEquals("https://ci/1", status.statuses.first().targetUrl)

        val details = parseRepositoryDetails(
            obj(
                """
                {
                  "owner": {"login": "octo"},
                  "name": "demo",
                  "description": "A demo",
                  "html_url": "https://github.com/octo/demo",
                  "default_branch": "main",
                  "private": false,
                  "archived": true,
                  "fork": false,
                  "template": false,
                  "stargazers_count": 5,
                  "forks_count": 1,
                  "subscribers_count": 4,
                  "open_issues_count": 6,
                  "topics": ["a"],
                  "language": "Kotlin",
                  "size": 100,
                  "pushed_at": "2026-12-18T12:00:00Z",
                  "parent": {"full_name": "upstream/demo"},
                  "permissions": {"admin": true},
                  "has_issues": false,
                  "has_wiki": true,
                  "has_pull_requests": false
                }
                """,
            ),
        )
        assertEquals("octo", details.owner)
        assertEquals("demo", details.repo)
        assertEquals(5L, details.stars)
        assertEquals(1L, details.forks)
        assertEquals(4L, details.watchers)
        assertEquals(6L, details.openIssues)
        assertEquals(listOf("a"), details.topics)
        assertEquals("upstream/demo", details.parent)
        assertTrue(details.canAdmin)
        assertTrue(details.isArchived)
        assertFalse(details.hasIssues)
        assertTrue(details.hasWiki)
        assertFalse(details.hasPullRequests)
    }
}
