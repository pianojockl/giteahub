package org.pianojockl.giteahub.data.forge

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.RepoRef

class ForgeApiTest {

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
    fun githubRepositoryAndCommit() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"description":"A repo","default_branch":"trunk","html_url":"https://github.com/owner/repo","pushed_at":"2026-12-18T12:00:00Z","private":true}""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """[{"sha":"abc","html_url":"https://github.com/owner/repo/commit/abc","commit":{"message":"Latest work","author":{"name":"Alice","date":"2026-12-17T10:00:00Z"},"committer":{"name":"Alice","date":"2026-12-17T11:00:00Z"}}}]""",
            ),
        )
        val api = GitHubApi(client, "secret-token", apiBase())
        val repo = api.getRepository(ref)
        val commit = api.getLatestCommit(ref, repo.defaultBranch)

        assertEquals("trunk", repo.defaultBranch)
        assertTrue(repo.isPrivate)
        assertEquals(1_797_595_200_000L, repo.updatedAt)
        assertEquals("Latest work", commit?.title)
        assertEquals(1_797_505_200_000L, commit?.date)

        val first = server.takeRequest()
        assertEquals("/repos/owner/repo", first.path)
        assertEquals("Bearer secret-token", first.getHeader("Authorization"))
        assertEquals("2022-11-28", first.getHeader("X-GitHub-Api-Version"))
        val second = server.takeRequest()
        assertEquals("/repos/owner/repo/commits?sha=trunk&per_page=1", second.path)
    }

    @Test
    fun githubEmptyRepositoryReturnsNullCommit() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"message":"Git Repository is empty."}"""))
        val api = GitHubApi(client, null, apiBase())
        assertEquals(null, api.getLatestCommit(ref, "main"))
    }

    @Test
    fun githubDirectoryAndRawFile() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """[{"name":"docs","path":"docs","type":"dir"},{"name":"a b.md","path":"docs/a b.md","type":"file","size":42}]""",
            ),
        )
        server.enqueue(
            MockResponse().setHeader("Content-Type", "text/markdown").setBody("# Hello"),
        )
        val api = GitHubApi(client, "tok", apiBase())
        val entries = api.listDirectory(ref, "main", "docs")
        assertEquals(2, entries.size)
        assertTrue(entries[0].isDirectory)
        assertEquals(42L, entries[1].size)

        val file = api.getFileBytes(ref, "main", "docs/a b.md")
        assertEquals("# Hello", String(file.bytes))
        assertEquals("text/markdown", file.contentType)

        val dirRequest = server.takeRequest()
        assertEquals("/repos/owner/repo/contents/docs?ref=main", dirRequest.path)
        val fileRequest = server.takeRequest()
        assertEquals("/repos/owner/repo/contents/docs/a%20b.md?ref=main", fileRequest.path)
        assertEquals("application/vnd.github.raw+json", fileRequest.getHeader("Accept"))
    }

    @Test
    fun githubMapsRateLimitError() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(403)
                .setHeader("X-RateLimit-Remaining", "0")
                .setHeader("X-RateLimit-Reset", "1797600000")
                .setBody("""{"message":"API rate limit exceeded"}"""),
        )
        val api = GitHubApi(client, null, apiBase())
        val error = runCatching { api.getRepository(ref) }.exceptionOrNull()
        assertTrue(error is ForgeException)
        assertTrue(error?.message.orEmpty().startsWith("Rate limit reached"))
    }

    @Test
    fun giteaRepositoryDirectoryAndRawFile() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"description":"On Gitea","default_branch":"main","html_url":"https://gitea.test/owner/repo","updated_at":"2026-12-18T12:00:00Z","private":false}""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """[{"name":"src","path":"src","type":"dir"},{"name":"README.md","path":"README.md","type":"file","size":12}]""",
            ),
        )
        server.enqueue(MockResponse().setHeader("Content-Type", "image/png").setBody("PNGDATA"))

        val api = GiteaApi(client, server.url("/").toString().trimEnd('/'), "gitea-token")
        val giteaRef = ref.copy(kind = ForgeKind.GITEA, serverUrl = "http://localhost")
        val repo = api.getRepository(giteaRef)
        assertEquals("On Gitea", repo.description)
        assertTrue(!repo.isPrivate)

        val entries = api.listDirectory(giteaRef, "main", "")
        assertEquals(listOf("src", "README.md"), entries.map { it.name })
        val raw = api.getFileBytes(giteaRef, "main", "assets/logo.png")
        assertEquals("PNGDATA", String(raw.bytes))

        val request = server.takeRequest()
        assertEquals("/api/v1/repos/owner/repo", request.path)
        assertEquals("token gitea-token", request.getHeader("Authorization"))
        val rootListing = server.takeRequest()
        assertEquals("/api/v1/repos/owner/repo/contents?ref=main", rootListing.path)
        val rawRequest = server.takeRequest()
        assertEquals("/api/v1/repos/owner/repo/raw/assets/logo.png?ref=main", rawRequest.path)
    }

    @Test
    fun githubStarImportPaginates() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """[{"owner":{"login":"a"},"name":"one","description":"First","html_url":"https://github.com/a/one"}]""",
            ),
        )
        val api = GitHubApi(client, "tok", apiBase())
        val stars = api.listStarred()
        assertEquals(1, stars.size)
        assertEquals("a", stars[0].owner)
        assertEquals("/user/starred?per_page=50&page=1", server.takeRequest().path)
    }

    @Test
    fun githubStarImportFallsBackForFineGrainedTokens() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"message":"Resource not accessible by personal access token"}"""))
        server.enqueue(MockResponse().setBody("""{"login":"me"}"""))
        server.enqueue(
            MockResponse().setBody(
                """[{"owner":{"login":"b"},"name":"two","description":null,"html_url":"https://github.com/b/two"}]""",
            ),
        )
        val api = GitHubApi(client, "fine-grained", apiBase())
        val stars = api.listStarred()
        assertEquals("b", stars.single().owner)
        assertEquals("/user/starred?per_page=50&page=1", server.takeRequest().path)
        assertEquals("/user", server.takeRequest().path)
        assertEquals("/users/me/starred?per_page=50&page=1", server.takeRequest().path)
    }
}
