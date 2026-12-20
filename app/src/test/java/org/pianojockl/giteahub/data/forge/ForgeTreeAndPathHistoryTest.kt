package org.pianojockl.giteahub.data.forge

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.RepoRef

class ForgeTreeAndPathHistoryTest {

    private lateinit var server: MockWebServer
    private val client = OkHttpClient()
    private val ref = RepoRef(ForgeKind.GITHUB, "https://github.com", "owner", "repo")

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun apiBase(): String = server.url("/").toString().trimEnd('/')

    @Test
    fun githubTreeAndFileHistory() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"sha":"tree-sha","tree":[{"path":"src","type":"tree"},{"path":"src/Main.kt","type":"blob","size":12},{"path":"docs/readme.md","type":"blob","size":4}],"truncated":false}""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """[{"sha":"c1","html_url":"https://github.com/o/r/commit/c1","commit":{"message":"Edit Main","author":{"name":"Alice","date":"2026-12-17T10:00:00Z"},"committer":{"name":"Alice","date":"2026-12-17T11:00:00Z"}}}]""",
            ),
        )
        val api = GitHubApi(client, "tok", apiBase())
        val tree = api.listTree(ref, "main")
        assertEquals(3, tree.entries.size)
        assertFalse(tree.truncated)
        assertTrue(tree.entries.first { it.path == "src" }.isDirectory)
        assertEquals(12L, tree.entries.first { it.path == "src/Main.kt" }.size)

        val commits = api.listCommitsForPath(ref, "main", "src/Main.kt", page = 1, perPage = 30)
        assertEquals("Edit Main", commits.single().title)

        assertEquals("/repos/owner/repo/git/trees/main?recursive=1", server.takeRequest().path)
        assertEquals(
            "/repos/owner/repo/commits?sha=main&path=src%2FMain.kt&per_page=30&page=1",
            server.takeRequest().path,
        )
    }

    @Test
    fun giteaTreeAndFileHistory() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"sha":"tree-sha","tree":[{"path":"src","type":"tree"},{"path":"src/Main.kt","type":"blob","size":12}],"truncated":false,"total_count":2,"page":1}""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """[{"sha":"c2","created":"2026-12-18T13:00:00+01:00","html_url":"https://gitea.test/o/r/commit/c2","commit":{"message":"Gitea edit","author":{"name":"Alice","date":"2026-12-18T12:00:00+01:00"}}}]""",
            ),
        )
        val api = GiteaApi(client, server.url("/").toString().trimEnd('/'), "gitea-token")
        val giteaRef = ref.copy(kind = ForgeKind.GITEA)
        val tree = api.listTree(giteaRef, "main")
        assertEquals(2, tree.entries.size)
        assertFalse(tree.truncated)
        assertEquals(12L, tree.entries.first { it.path == "src/Main.kt" }.size)

        val commits = api.listCommitsForPath(giteaRef, "main", "src/Main.kt", page = 1, perPage = 30)
        assertEquals("Gitea edit", commits.single().title)

        assertEquals(
            "/api/v1/repos/owner/repo/git/trees/main?recursive=true&page=1&per_page=1000",
            server.takeRequest().path,
        )
        assertEquals(
            "/api/v1/repos/owner/repo/commits?sha=main&path=src%2FMain.kt&limit=30&page=1&stat=false&verification=false&files=false",
            server.takeRequest().path,
        )
    }
}
