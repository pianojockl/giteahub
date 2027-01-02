package org.pianojockl.giteahub.data.forge

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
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
import java.util.Base64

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

    @Test
    fun githubAccountReposRefsCommitsAndCommitDetail() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """[{"owner":{"login":"org"},"name":"project","description":"Mine","html_url":"https://github.com/org/project"}]""",
            ),
        )
        server.enqueue(MockResponse().setBody("""[{"name":"main","commit":{"sha":"branch-sha"}}]"""))
        server.enqueue(MockResponse().setBody("""[{"name":"v1.0","commit":{"sha":"tag-sha"}}]"""))
        server.enqueue(
            MockResponse().setBody(
                """[{"sha":"c1","html_url":"https://github.com/o/r/commit/c1","commit":{"message":"History item","author":{"name":"Alice","date":"2026-12-17T10:00:00Z"},"committer":{"name":"Alice","date":"2026-12-17T11:00:00Z"}}}]""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """{"sha":"abc123","html_url":"https://github.com/o/r/commit/abc123","commit":{"message":"Fix sorting","author":{"name":"Alice","date":"2026-12-17T10:00:00Z"},"committer":{"name":"Alice","date":"2026-12-17T11:00:00Z"}},"files":[{"filename":"README.md","status":"modified","additions":2,"deletions":1,"changes":3,"patch":"@@ -1 +1,2 @@\n-old\n+new"}]}""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """[{"sha":"last","commit":{"message":"Touch docs","author":{"name":"A","date":"2026-12-16T10:00:00Z"},"committer":{"name":"A","date":"2026-12-16T11:00:00Z"}}}]""",
            ),
        )

        val api = GitHubApi(client, "tok", apiBase())
        val repos = api.listAccountRepos()
        assertEquals("project", repos.single().repo)
        val refs = api.listRefs(ref)
        assertEquals("branch-sha", refs.branches.single().sha)
        assertEquals("v1.0", refs.tags.single().name)
        val commits = api.listCommits(ref, "main", page = 2, perPage = 30)
        assertEquals("c1", commits.single().sha)
        val detail = api.getCommit(ref, "abc123")
        assertEquals("Fix sorting", detail.title)
        assertEquals("README.md", detail.files.single().filename)
        assertEquals(2, detail.files.single().additions)
        val touched = api.getPathLastModified(ref, "main", "docs/a b.md")
        assertEquals(1_797_418_800_000L, touched)

        assertEquals(
            "/user/repos?affiliation=owner,collaborator,organization_member&per_page=50&page=1",
            server.takeRequest().path,
        )
        assertEquals("/repos/owner/repo/branches?per_page=100&page=1", server.takeRequest().path)
        assertEquals("/repos/owner/repo/tags?per_page=100&page=1", server.takeRequest().path)
        assertEquals("/repos/owner/repo/commits?sha=main&per_page=30&page=2", server.takeRequest().path)
        assertEquals("/repos/owner/repo/commits/abc123", server.takeRequest().path)
        assertEquals(
            "/repos/owner/repo/commits?sha=main&path=docs%2Fa%20b.md&per_page=1",
            server.takeRequest().path,
        )
    }

    @Test
    fun giteaAccountReposRefsCommitsAndCommitDetail() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """[{"owner":{"login":"me"},"name":"notes","description":"Mine","html_url":"https://gitea.test/me/notes"}]""",
            ),
        )
        server.enqueue(MockResponse().setBody("""[{"name":"main","commit":{"id":"branch-sha"}}]"""))
        server.enqueue(
            MockResponse().setBody("""[{"name":"v2","id":"tag-id","commit":{"sha":"tag-sha"}}]"""),
        )
        server.enqueue(
            MockResponse().setBody(
                """[{"sha":"c2","created":"2026-12-18T13:00:00+01:00","html_url":"https://gitea.test/o/r/commit/c2","commit":{"message":"Gitea history","author":{"name":"Alice","date":"2026-12-18T12:00:00+01:00"}}}]""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """{"sha":"def456","created":"2026-12-18T13:00:00+01:00","html_url":"https://gitea.test/o/r/commit/def456","commit":{"message":"Gitea detail","author":{"name":"Alice","date":"2026-12-18T12:00:00+01:00"},"committer":{"name":"Bob","date":"2026-12-18T13:00:00+01:00"}}}""",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                "diff --git a/a.txt b/a.txt\n--- a/a.txt\n+++ b/a.txt\n@@ -1 +1 @@\n-old\n+new\n",
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """[{"sha":"last","created":"2026-12-16T13:00:00+01:00","commit":{"message":"Touch","author":{"name":"A","date":"2026-12-16T12:00:00+01:00"}}}]""",
            ),
        )

        val api = GiteaApi(client, server.url("/").toString().trimEnd('/'), "gitea-token")
        val giteaRef = ref.copy(kind = ForgeKind.GITEA)
        val repos = api.listAccountRepos()
        assertEquals("notes", repos.single().repo)
        val refs = api.listRefs(giteaRef)
        assertEquals("branch-sha", refs.branches.single().sha)
        assertEquals("tag-sha", refs.tags.single().sha)
        val commits = api.listCommits(giteaRef, "main", page = 1, perPage = 30)
        assertEquals("Gitea history", commits.single().title)
        val detail = api.getCommit(giteaRef, "def456")
        assertEquals("Gitea detail", detail.title)
        assertEquals("a.txt", detail.files.single().filename)
        assertEquals(1, detail.files.single().additions)
        val touched = api.getPathLastModified(giteaRef, "main", "src/file.kt")
        assertEquals(1_797_418_800_000L, touched)

        assertEquals("/api/v1/user/repos?limit=50&page=1", server.takeRequest().path)
        assertEquals("/api/v1/repos/owner/repo/branches?limit=50&page=1", server.takeRequest().path)
        assertEquals("/api/v1/repos/owner/repo/tags?limit=50&page=1", server.takeRequest().path)
        assertEquals(
            "/api/v1/repos/owner/repo/commits?sha=main&limit=30&page=1&stat=false&verification=false&files=false",
            server.takeRequest().path,
        )
        assertEquals("/api/v1/repos/owner/repo/git/commits/def456", server.takeRequest().path)
        assertEquals("/api/v1/repos/owner/repo/git/commits/def456.diff", server.takeRequest().path)
        assertEquals(
            "/api/v1/repos/owner/repo/commits?sha=main&path=src%2Ffile.kt&limit=1&stat=false&verification=false&files=false",
            server.takeRequest().path,
        )
    }
    @Test
    fun githubGraphqlBatchesPathDatesForSignedInAccounts() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"data":{"repository":{"object":{"__typename":"Commit","p0":{"nodes":[{"committedDate":"2026-12-18T12:00:00Z"}]},"p1":{"nodes":[]}}}}}""",
            ),
        )
        val api = GitHubApi(client, "tok", apiBase())
        val dates = api.getPathsLastModified(ref, "main", listOf("README.md", "docs"))
        assertEquals(1_797_595_200_000L, dates?.get("README.md"))
        assertTrue(dates != null && dates.containsKey("docs") && dates["docs"] == null)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/graphql", request.path)
        val rawBody = request.body.readUtf8()
        val gqlQuery = ((forgeJson.parseToJsonElement(rawBody) as JsonObject)["query"])
            ?.jsonPrimitive?.contentOrNull.orEmpty()
        assertTrue(gqlQuery.contains("object(expression: \"main\")"))
        assertTrue(gqlQuery.contains("history(first: 1, path: \"README.md\")"))
        assertTrue(gqlQuery.contains("history(first: 1, path: \"docs\")"))
        assertEquals("Bearer tok", request.getHeader("Authorization"))

        // Without a token the batched lookup is not attempted; callers use cached REST lookups.
        assertEquals(null, GitHubApi(client, null, apiBase()).getPathsLastModified(ref, "main", listOf("README.md")))
    }

    @Test
    fun githubStreamsLargeFileWithoutBufferLimit() = runBlocking {
        server.enqueue(MockResponse().setBody("streamed-body"))
        val api = GitHubApi(client, "tok", apiBase())
        var received = ""
        api.streamFile(ref, "main", "assets/big.bin") { input -> received = String(input.readBytes()) }
        assertEquals("streamed-body", received)
        val request = server.takeRequest()
        assertEquals("/repos/owner/repo/contents/assets/big.bin?ref=main", request.path)
        assertEquals("application/vnd.github.raw+json", request.getHeader("Accept"))
    }

    @Test
    fun githubReportsTooLargePreviewWithoutReadingBody() = runBlocking {
        val huge = ForgeLimits.MAX_RESPONSE_BYTES + 1L
        server.enqueue(MockResponse().setBody("tiny").setHeader("Content-Length", huge.toString()))
        val api = GitHubApi(client, "tok", apiBase())
        val error = runCatching { api.getFileBytes(ref, "main", "assets/huge.bin") }.exceptionOrNull()
        assertTrue(error is FileTooLargeException)
        assertEquals(huge, (error as FileTooLargeException).fileSize)
    }

    @Test
    fun githubArchiveRedirectsAndEditRoundTrip() = runBlocking {
        // Archive download: 302 -> follow manually, keep auth on the same/allowed host.
        server.enqueue(
            MockResponse().setResponseCode(302).setHeader("Location", server.url("/codeload.zip").toString()),
        )
        server.enqueue(MockResponse().setBody("ZIPDATA"))
        val api = GitHubApi(client, "tok", apiBase())
        var archive = ""
        api.streamArchive(ref, "main") { input -> archive = String(input.readBytes()) }
        assertEquals("ZIPDATA", archive)
        val archiveRequest = server.takeRequest()
        assertEquals("/repos/owner/repo/zipball/main", archiveRequest.path)
        assertEquals("Bearer tok", archiveRequest.getHeader("Authorization"))
        val redirected = server.takeRequest()
        assertEquals("/codeload.zip", redirected.path)
        assertEquals("Bearer tok", redirected.getHeader("Authorization"))

        // Editable file read.
        val oldContent = Base64.getEncoder().encodeToString("old\n".toByteArray())
        server.enqueue(
            MockResponse().setBody(
                """{"type":"file","sha":"blob-old","size":4,"encoding":"base64","content":"$oldContent"}""",
            ),
        )
        val file = api.getFileForEdit(ref, "main", "docs/a.md")
        assertEquals("blob-old", file.sha)
        assertEquals("old\n", file.text)
        assertEquals("/repos/owner/repo/contents/docs/a.md?ref=main", server.takeRequest().path)

        // Successful commit with content, sha, branch and message.
        server.enqueue(
            MockResponse().setBody(
                """{"content":{"sha":"blob-new"},"commit":{"sha":"commit-new","html_url":"https://github.com/o/r/commit/commit-new"}}""",
            ),
        )
        val result = api.putFile(ref, "main", "docs/a.md", encodeBase64Utf8("new\n"), "blob-old", "Update docs")
        assertEquals("commit-new", result.commitSha)
        assertEquals("blob-new", result.contentSha)
        val putRequest = server.takeRequest()
        assertEquals("PUT", putRequest.method)
        assertEquals("/repos/owner/repo/contents/docs/a.md", putRequest.path)
        val putBody = forgeJson.parseToJsonElement(putRequest.body.readUtf8()) as JsonObject
        assertEquals("main", putBody["branch"]?.jsonPrimitive?.contentOrNull)
        assertEquals("blob-old", putBody["sha"]?.jsonPrimitive?.contentOrNull)
        assertEquals("Update docs", putBody["message"]?.jsonPrimitive?.contentOrNull)
        assertEquals("new\n", String(Base64.getDecoder().decode(putBody["content"]?.jsonPrimitive?.contentOrNull)))

        // Stale SHA -> 409 conflict with a clear message.
        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"message":"sha does not match"}"""))
        val conflict = runCatching {
            api.putFile(ref, "main", "docs/a.md", encodeBase64Utf8("conflict\n"), "stale-sha", "Conflict")
        }.exceptionOrNull()
        assertTrue(conflict is ForgeException)
        assertEquals(409, (conflict as ForgeException).statusCode)
        assertTrue(conflict.message.orEmpty().startsWith("Conflict:"))
        server.takeRequest()
        Unit
    }

    @Test
    fun giteaArchiveUsesArchiveEndpoint() = runBlocking {
        server.enqueue(MockResponse().setBody("GITEAZIP"))
        val api = GiteaApi(client, server.url("/").toString().trimEnd('/'), "gitea-token")
        val giteaRef = ref.copy(kind = ForgeKind.GITEA)
        var archive = ""
        api.streamArchive(giteaRef, "main") { input -> archive = String(input.readBytes()) }
        assertEquals("GITEAZIP", archive)
        val request = server.takeRequest()
        assertEquals("/api/v1/repos/owner/repo/archive/main.zip", request.path)
        assertEquals("token gitea-token", request.getHeader("Authorization"))
    }


    @Test
    fun githubPullRequestDiffReleasesStatusAndRepositoryDetails() {
        runBlocking {
            val diff = """
                diff --git a/a.txt b/a.txt
                --- a/a.txt
                +++ b/a.txt
                @@ -1 +1 @@
                -old
                +new
            """.trimIndent()
            server.enqueue(MockResponse().setHeader("Content-Type", "application/vnd.github.diff").setBody(diff))
            server.enqueue(
                MockResponse().setBody(
                    """[{"id":1,"tag_name":"v1.0","name":"First","body":"Notes","draft":false,"prerelease":false,"html_url":"https://github.com/owner/repo/releases/tag/v1.0","published_at":"2026-12-18T12:00:00Z","author":{"login":"alice"},"assets":[{"name":"app.apk","size":1234,"browser_download_url":"https://github.com/owner/repo/releases/download/v1.0/app.apk"}]}]""",
                ),
            )
            server.enqueue(
                MockResponse().setBody(
                    """{"state":"success","statuses":[{"context":"ci/build","description":"Passed","state":"success","target_url":"https://ci/1"}]}""",
                ),
            )
            server.enqueue(
                MockResponse().setBody(
                    """{"owner":{"login":"owner"},"name":"repo","description":"D","html_url":"https://github.com/owner/repo","default_branch":"main","stargazers_count":9,"forks_count":2,"subscribers_count":4,"open_issues_count":1,"topics":["topic"],"language":"Kotlin","permissions":{"admin":true}}""",
                ),
            )
            server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))

            val api = GitHubApi(client, "tok", apiBase())
            val files = api.getPullRequestDiff(ref, 3)
            assertEquals(1, files.size)
            assertEquals("a.txt", files.single().filename)

            val releases = api.listReleases(ref)
            assertEquals(1, releases.size)
            assertEquals("v1.0", releases.single().tagName)
            assertEquals("alice", releases.single().author)
            assertEquals("https://github.com/owner/repo/archive/refs/tags/v1.0.zip", releases.single().sourceZipUrl)
            assertEquals("app.apk", releases.single().assets.single().name)

            val status = api.getCommitStatus(ref, "abc")
            assertEquals("success", status?.state)
            assertEquals("ci/build", status?.statuses?.single()?.context)

            val details = api.getRepositoryDetails(ref)
            assertEquals("main", details.defaultBranch)
            assertEquals(9L, details.stars)
            assertEquals(listOf("topic"), details.topics)
            assertTrue(details.canAdmin)
            assertEquals(null, api.getCommitStatus(ref, "missing"))

            val diffRequest = server.takeRequest()
            assertEquals("/repos/owner/repo/pulls/3", diffRequest.path)
            assertEquals("application/vnd.github.diff", diffRequest.getHeader("Accept"))
            assertEquals("/repos/owner/repo/releases?per_page=30&page=1", server.takeRequest().path)
            assertEquals("/repos/owner/repo/commits/abc/status", server.takeRequest().path)
            assertEquals("/repos/owner/repo", server.takeRequest().path)
            assertEquals("/repos/owner/repo/commits/missing/status", server.takeRequest().path)
        }
    }

    @Test
    fun giteaSearchManagementAndUnadopted() {
        runBlocking {
            server.enqueue(
                MockResponse().setBody(
                    """{"ok":true,"data":[{"owner":{"username":"a"},"name":"cat","description":"Cats","stars_count":5,"topics":["cats"]}]}""",
                ),
            )
            server.enqueue(
                MockResponse().setBody(
                    """[{"number":2,"title":"Bug","state":"open","user":{"login":"bob"},"repository":{"full_name":"a/cat"},"html_url":"https://gitea/a/cat/issues/2"}]""",
                ),
            )
            server.enqueue(
                MockResponse().setBody("""[{"login":"carol","type":"User","html_url":"https://gitea/carol"}]"""),
            )
            server.enqueue(MockResponse().setBody("""[{"login":"acme","type":"Organization","html_url":"https://gitea/acme"}]"""))
            server.enqueue(MockResponse().setBody("""["acme/old","acme/older"]"""))
            server.enqueue(MockResponse().setBody("""{"ok":true}"""))

            val api = GiteaApi(client, server.url("/").toString().trimEnd('/'), "gtok")
            val giteaRef = ref.copy(kind = ForgeKind.GITEA, serverUrl = server.url("/").toString().trimEnd('/'))

            val repos = api.searchRepositories("cat")
            assertEquals("cat", repos.single().repo)
            assertEquals(5L, repos.single().stars)
            assertEquals(listOf("cats"), repos.single().topics)

            val issues = api.searchIssues("bug")
            assertEquals(2L, issues.single().number)
            assertEquals("a/cat", issues.single().repository)

            assertEquals("carol", api.searchUsers("bob", organizations = false).single().login)
            assertEquals("acme", api.searchUsers("acme", organizations = true).single().login)
            assertEquals(listOf("acme/old", "acme/older"), api.listUnadoptedRepos())
            api.adoptRepository("acme", "old")

            assertEquals("/api/v1/repos/search?q=cat&limit=30", server.takeRequest().path)
            assertEquals("/api/v1/repos/issues/search?q=bug&state=all&type=issues&limit=30", server.takeRequest().path)
            assertEquals("/api/v1/users/search?q=bob&limit=30", server.takeRequest().path)
            assertEquals("/api/v1/users/search?q=acme&limit=30", server.takeRequest().path)
            assertEquals("/api/v1/admin/unadopted?limit=100", server.takeRequest().path)
            val adopt = server.takeRequest()
            assertEquals("POST", adopt.method)
            assertEquals("/api/v1/admin/unadopted", adopt.path)
        }
    }


    @Test
    fun githubIssueAndPullRequestWrites() {
        runBlocking {
            server.enqueue(
                MockResponse().setBody(
                    """{"user":{"login":"alice"},"body":"Looks good","created_at":"2026-12-18T12:00:00Z"}""",
                ),
            )
            server.enqueue(
                MockResponse().setBody(
                    """{"number":12,"title":"New issue","state":"open","user":{"login":"alice"},"html_url":"https://github.com/owner/repo/issues/12"}""",
                ),
            )
            server.enqueue(MockResponse().setBody("""{"number":12,"state":"closed"}"""))
            server.enqueue(MockResponse().setBody("""{"number":3,"state":"closed"}"""))
            server.enqueue(MockResponse().setBody("""{"merged":true,"message":"done"}"""))

            val api = GitHubApi(client, "write-tok", apiBase())
            val comment = api.addIssueComment(ref, 5, "Looks good")
            assertEquals("alice", comment.author)
            assertEquals("Looks good", comment.body)
            val issue = api.createIssue(ref, "New issue", "Details")
            assertEquals(12L, issue.number)
            api.setIssueState(ref, 12, "closed")
            api.setPullRequestState(ref, 3, "closed")
            api.mergePullRequest(ref, 3, "squash", "Squash it")

            val commentReq = server.takeRequest()
            assertEquals("POST", commentReq.method)
            assertEquals("/repos/owner/repo/issues/5/comments", commentReq.path)
            assertTrue(commentReq.body.readUtf8().contains("Looks good"))
            val createReq = server.takeRequest()
            assertEquals("POST", createReq.method)
            assertEquals("/repos/owner/repo/issues", createReq.path)
            assertTrue(createReq.body.readUtf8().contains("New issue"))
            val stateReq = server.takeRequest()
            assertEquals("PATCH", stateReq.method)
            assertEquals("/repos/owner/repo/issues/12", stateReq.path)
            assertTrue(stateReq.body.readUtf8().contains("closed"))
            val prReq = server.takeRequest()
            assertEquals("PATCH", prReq.method)
            assertEquals("/repos/owner/repo/pulls/3", prReq.path)
            val mergeReq = server.takeRequest()
            assertEquals("PUT", mergeReq.method)
            assertEquals("/repos/owner/repo/pulls/3/merge", mergeReq.path)
            val mergeBody = mergeReq.body.readUtf8()
            assertTrue(mergeBody.contains("squash"))
            assertTrue(mergeBody.contains("Squash it"))
        }
    }

    @Test
    fun giteaIssueAndPullRequestWrites() {
        runBlocking {
            server.enqueue(MockResponse().setBody("""{"user":{"login":"alice"},"body":"Hi"}"""))
            server.enqueue(
                MockResponse().setBody(
                    """{"number":7,"title":"Bug","state":"open","user":{"login":"alice"},"repository":{"full_name":"owner/repo"}}""",
                ),
            )
            server.enqueue(MockResponse().setBody("""{"number":7,"state":"closed"}"""))
            server.enqueue(MockResponse().setBody("""{"number":2,"state":"closed"}"""))
            server.enqueue(MockResponse().setBody("""{"merged":true}"""))

            val api = GiteaApi(client, server.url("/").toString().trimEnd('/'), "write-tok")
            val giteaRef = ref.copy(kind = ForgeKind.GITEA, serverUrl = server.url("/").toString().trimEnd('/'))
            assertEquals("Hi", api.addIssueComment(giteaRef, 7, "Hi").body)
            assertEquals(7L, api.createIssue(giteaRef, "Bug", "Body").number)
            api.setIssueState(giteaRef, 7, "closed")
            api.setPullRequestState(giteaRef, 2, "closed")
            api.mergePullRequest(giteaRef, 2, "merge", null)

            val commentReq = server.takeRequest()
            assertEquals("POST", commentReq.method)
            assertEquals("/api/v1/repos/owner/repo/issues/7/comments", commentReq.path)
            val createReq = server.takeRequest()
            assertEquals("/api/v1/repos/owner/repo/issues", createReq.path)
            assertTrue(createReq.body.readUtf8().contains("Bug"))
            val stateReq = server.takeRequest()
            assertEquals("PATCH", stateReq.method)
            assertEquals("/api/v1/repos/owner/repo/issues/7", stateReq.path)
            val prReq = server.takeRequest()
            assertEquals("PATCH", prReq.method)
            assertEquals("/api/v1/repos/owner/repo/pulls/2", prReq.path)
            val mergeReq = server.takeRequest()
            assertEquals("POST", mergeReq.method)
            assertEquals("/api/v1/repos/owner/repo/pulls/2/merge", mergeReq.path)
            val mergeBody = mergeReq.body.readUtf8()
            assertTrue(mergeBody.contains("\"do\":\"merge\""))
        }
    }


    @Test
    fun githubStarWatchProbesNotificationsProfileAndAsset() {
        runBlocking {
            server.enqueue(MockResponse().setResponseCode(204))
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"subscribed":true}"""))
            server.enqueue(
                MockResponse().setBody(
                    """[{"id":"5","unread":true,"updated_at":"2026-12-18T12:00:00Z","subject":{"title":"Hi","type":"Issue","url":"https://api.github.com/repos/owner/repo/issues/1"},"repository":{"full_name":"owner/repo","html_url":"https://github.com/owner/repo"}}]""",
                ),
            )
            server.enqueue(MockResponse().setResponseCode(205))
            server.enqueue(MockResponse().setResponseCode(205))
            server.enqueue(
                MockResponse().setBody(
                    """{"login":"alice","name":"Alice","html_url":"https://github.com/alice","followers":3,"public_repos":2,"type":"User"}""",
                ),
            )
            server.enqueue(
                MockResponse().setBody("""[{"owner":{"login":"alice"},"name":"one","html_url":"https://github.com/alice/one","stargazers_count":4}]"""),
            )
            server.enqueue(MockResponse().setBody("ASSETBYTES"))

            val api = GitHubApi(client, "tok", apiBase())
            assertEquals(true, api.isStarred(ref))
            assertEquals(false, api.isStarred(ref))
            assertEquals(true, api.isWatching(ref))
            val notifications = api.listNotifications()
            assertEquals("Hi", notifications.single().title)
            assertEquals("https://github.com/owner/repo/issues/1", notifications.single().htmlUrl)
            api.markNotificationRead("5")
            api.markAllNotificationsRead()
            val profile = api.getUserProfile("alice")
            assertEquals("Alice", profile.displayName)
            assertEquals(3L, profile.followers)
            val repos = api.getUserRepositories("alice")
            assertEquals("one", repos.single().repo)
            assertEquals(4L, repos.single().stars)
            val asset = org.pianojockl.giteahub.data.model.ReleaseAsset(
                name = "app.apk",
                size = 10,
                downloadUrl = "https://example.invalid/app.apk",
                id = 9,
                apiUrl = server.url("/repos/owner/repo/releases/assets/9").toString(),
            )
            val bytes = java.io.ByteArrayOutputStream()
            api.streamReleaseAsset(ref, asset) { input -> input.copyTo(bytes) }
            assertEquals("ASSETBYTES", bytes.toString(Charsets.UTF_8.name()))

            assertEquals("/user/starred/owner/repo", server.takeRequest().path)
            assertEquals("/user/starred/owner/repo", server.takeRequest().path)
            assertEquals("/repos/owner/repo/subscription", server.takeRequest().path)
            assertEquals("/notifications?all=false&per_page=30", server.takeRequest().path)
            val readThread = server.takeRequest()
            assertEquals("PUT", readThread.method)
            assertEquals("/notifications/threads/5", readThread.path)
            val markAll = server.takeRequest()
            assertEquals("PUT", markAll.method)
            assertEquals("/notifications", markAll.path)
            assertTrue(markAll.body.readUtf8().contains("true"))
            assertEquals("/users/alice", server.takeRequest().path)
            assertEquals("/users/alice/repos?per_page=30&page=1&sort=updated", server.takeRequest().path)
            val assetReq = server.takeRequest()
            assertEquals("/repos/owner/repo/releases/assets/9", assetReq.path)
            assertEquals("application/octet-stream", assetReq.getHeader("Accept"))
        }
    }

    @Test
    fun giteaNotificationsProfileAndAssetPaths() {
        runBlocking {
            server.enqueue(
                MockResponse().setBody(
                    """[{"id":7,"unread":true,"updated_at":"2026-12-18T12:00:00Z","subject":{"title":"PR","type":"Pull","html_url":"https://gitea/owner/repo/pulls/2","state":"open"},"repository":{"full_name":"owner/repo","html_url":"https://gitea/owner/repo"}}]""",
                ),
            )
            server.enqueue(MockResponse().setResponseCode(205))
            server.enqueue(MockResponse().setResponseCode(205))
            server.enqueue(
                MockResponse().setBody(
                    """{"login":"alice","full_name":"Alice","html_url":"https://gitea/alice","followers_count":2}""",
                ),
            )
            server.enqueue(
                MockResponse().setBody("""[{"owner":{"username":"alice"},"name":"one","html_url":"https://gitea/alice/one"}]"""),
            )
            server.enqueue(MockResponse().setBody("GITEAASSET"))

            val api = GiteaApi(client, server.url("/").toString().trimEnd('/'), "gtok")
            val giteaRef = ref.copy(kind = ForgeKind.GITEA, serverUrl = server.url("/").toString().trimEnd('/'))
            val notifications = api.listNotifications()
            assertEquals("Pull", notifications.single().type)
            assertEquals("https://gitea/owner/repo/pulls/2", notifications.single().htmlUrl)
            api.markNotificationRead("7")
            api.markAllNotificationsRead()
            assertEquals("Alice", api.getUserProfile("alice").displayName)
            assertEquals("one", api.getUserRepositories("alice").single().repo)
            val asset = org.pianojockl.giteahub.data.model.ReleaseAsset(
                name = "asset.zip",
                size = 3,
                downloadUrl = null,
                id = 11,
                apiUrl = server.url("/repos/owner/repo/releases/3/assets/11").toString(),
            )
            val bytes = java.io.ByteArrayOutputStream()
            api.streamReleaseAsset(giteaRef, asset) { input -> input.copyTo(bytes) }
            assertEquals("GITEAASSET", bytes.toString(Charsets.UTF_8.name()))

            assertEquals("/api/v1/notifications?all=false&limit=30", server.takeRequest().path)
            val thread = server.takeRequest()
            assertEquals("PATCH", thread.method)
            assertEquals("/api/v1/notifications/threads/7?to-status=read", thread.path)
            val markAll = server.takeRequest()
            assertEquals("PUT", markAll.method)
            assertEquals("/api/v1/notifications?to-status=read", markAll.path)
            assertEquals("/api/v1/users/alice", server.takeRequest().path)
            assertEquals("/api/v1/users/alice/repos?limit=30&page=1", server.takeRequest().path)
            assertEquals("/repos/owner/repo/releases/3/assets/11", server.takeRequest().path)
        }
    }


    @Test
    fun giteaWikiListsAndDecodesPages() {
        runBlocking {
            server.enqueue(
                MockResponse().setBody(
                    """[{"title":"Home","html_url":"https://gitea/owner/repo/wiki/Home","sub_url":"/owner/repo/wiki/Home"},{"title":"Install Guide","html_url":"https://gitea/owner/repo/wiki/Install-Guide"}]""",
                ),
            )
            val content = "# Hello\n\nWiki content"
            val encoded = java.util.Base64.getEncoder().encodeToString(content.toByteArray())
            server.enqueue(
                MockResponse().setBody(
                    """{"title":"Home","content_base64":"$encoded","html_url":"https://gitea/owner/repo/wiki/Home"}""",
                ),
            )
            val api = GiteaApi(client, server.url("/").toString().trimEnd('/'), "gtok")
            val giteaRef = ref.copy(kind = ForgeKind.GITEA, serverUrl = server.url("/").toString().trimEnd('/'))
            val pages = api.listWikiPages(giteaRef)
            assertEquals(listOf("Home", "Install Guide"), pages.map { it.title })
            assertEquals("https://gitea/owner/repo/wiki/Home", pages.first().htmlUrl)
            val page = api.getWikiPage(giteaRef, "Home")
            assertEquals("Home", page.title)
            assertEquals(content, page.markdown)
            assertEquals("/api/v1/repos/owner/repo/wiki/pages", server.takeRequest().path)
            assertEquals("/api/v1/repos/owner/repo/wiki/page/Home", server.takeRequest().path)
        }
    }

    @Test
    fun githubWikiIsReportedUnsupported() {
        runBlocking {
            val api = GitHubApi(client, "tok", apiBase())
            val error = runCatching { api.listWikiPages(ref) }.exceptionOrNull()
            assertTrue(error is ForgeException)
        }
    }

}
