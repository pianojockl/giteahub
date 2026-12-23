package org.pianojockl.giteahub.data.forge

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.UserSummary
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.util.Date
import java.util.Locale

internal val forgeJson = Json { ignoreUnknownKeys = true; isLenient = true }

internal fun enc(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")

/** Encodes a repo path while keeping '/' separators. */
internal fun encPath(path: String): String =
    path.split('/').filter { it.isNotEmpty() }.joinToString("/") { enc(it) }

internal fun parseDate(value: String?): Long? {
    if (value.isNullOrBlank()) return null
    return runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrNull()
}

internal fun JsonObject.str(name: String): String? {
    val element = this[name] ?: return null
    if (element is JsonNull) return null
    return (element as? JsonPrimitive)?.contentOrNull
}

internal fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull

internal fun JsonObject.bool(name: String): Boolean = (this[name] as? JsonPrimitive)?.booleanOrNull ?: false

internal fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

internal fun JsonObject.arr(name: String): JsonArray? = this[name] as? JsonArray

internal fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject

/** Small shared HTTP layer for GitHub and Gitea API calls. */
internal class ForgeHttp(
    private val client: OkHttpClient,
    private val authHeader: Pair<String, String>?,
    private val extraHeaders: Map<String, String> = emptyMap(),
) {
    suspend fun getText(url: String, accept: String = "application/json"): String =
        withContext(Dispatchers.IO) {
            execute(url, accept).use { response ->
                val bytes = response.body?.let { readLimited(it.byteStream()) } ?: ByteArray(0)
                checkResponse(response, bytes)
                String(bytes, Charsets.UTF_8)
            }
        }

    /** Returns the HTTP status code without mapping 4xx responses to exceptions (state probes). */
    suspend fun getStatusCode(url: String): Int = withContext(Dispatchers.IO) {
        val request = newRequestBuilder(url, "application/json").get().build()
        executeRequest(request).use { it.code }
    }

    suspend fun getJson(url: String, accept: String = "application/json"): JsonElement =
        forgeJson.parseToJsonElement(getText(url, accept))

    suspend fun postJson(url: String, jsonBody: String): JsonElement = withContext(Dispatchers.IO) {
        val request = newRequestBuilder(url, "application/json")
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeJsonRequest(request)
    }

    /** PUT with a JSON body where the server responds with 204/205 and no JSON body. */
    suspend fun putJsonNoContent(url: String, jsonBody: String) = withContext(Dispatchers.IO) {
        val request = newRequestBuilder(url, "application/json")
            .put(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeRequest(request).use { response ->
            val bytes = response.body?.let { readLimited(it.byteStream()) } ?: ByteArray(0)
            checkResponse(response, bytes)
        }
    }

    suspend fun patchEmpty(url: String) = sendEmpty("PATCH", url)

    suspend fun putJson(url: String, jsonBody: String): JsonElement = withContext(Dispatchers.IO) {
        val request = newRequestBuilder(url, "application/json")
            .put(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeJsonRequest(request)
    }

    suspend fun patchJson(url: String, jsonBody: String): JsonElement = withContext(Dispatchers.IO) {
        val request = newRequestBuilder(url, "application/json")
            .patch(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeJsonRequest(request)
    }

    suspend fun deleteJson(url: String, jsonBody: String): JsonElement = withContext(Dispatchers.IO) {
        val request = newRequestBuilder(url, "application/json")
            .delete(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeJsonRequest(request)
    }

    suspend fun delete(url: String) = sendEmpty("DELETE", url)

    suspend fun putEmpty(url: String) = sendEmpty("PUT", url)

    suspend fun postEmpty(url: String) = sendEmpty("POST", url)

    private suspend fun sendEmpty(method: String, url: String) = withContext(Dispatchers.IO) {
        val empty = ByteArray(0).toRequestBody(null)
        val builder = newRequestBuilder(url, "application/json")
        when (method) {
            "PUT" -> builder.put(empty)
            "POST" -> builder.post(empty)
            "PATCH" -> builder.patch(empty)
            else -> builder.delete()
        }
        executeRequest(builder.build()).use { response ->
            val bytes = response.body?.let { readLimited(it.byteStream()) } ?: ByteArray(0)
            checkResponse(response, bytes)
        }
    }

    private fun executeJsonRequest(request: Request): JsonElement =
        executeRequest(request).use { response ->
            val bytes = response.body?.let { readLimited(it.byteStream()) } ?: ByteArray(0)
            checkResponse(response, bytes)
            forgeJson.parseToJsonElement(String(bytes, Charsets.UTF_8))
        }

    suspend fun getBytes(url: String, accept: String): FilePayloadResult = withContext(Dispatchers.IO) {
        execute(url, accept).use { response ->
            val body = response.body
            if (!response.isSuccessful) {
                val bytes = body?.let { readLimited(it.byteStream()) } ?: ByteArray(0)
                checkResponse(response, bytes)
            }
            val contentType = response.header("Content-Type")
            val length = body?.contentLength() ?: -1L
            if (length > ForgeLimits.MAX_RESPONSE_BYTES) {
                throw FileTooLargeException(fileSize = length, contentType = contentType)
            }
            val bytes = body?.let { readLimited(it.byteStream()) } ?: ByteArray(0)
            FilePayloadResult(bytes, contentType)
        }
    }

    /** Streams a successful response body directly to [sink] without buffering it in memory. */
    suspend fun stream(url: String, accept: String, sink: (InputStream) -> Unit) = withContext(Dispatchers.IO) {
        execute(url, accept).use { response ->
            val body = response.body ?: throw ForgeException(null, "The server returned an empty response.")
            if (!response.isSuccessful) {
                val bytes = runCatching { readLimited(body.byteStream()) }.getOrDefault(ByteArray(0))
                checkResponse(response, bytes)
            }
            body.byteStream().use { input -> sink(input) }
        }
    }

    /**
     * Downloads an archive while following redirects manually. The Authorization header
     * is only forwarded to hosts explicitly allowed for this forge (for example GitHub's
     * api.github.com -> codeload.github.com archive redirect).
     */
    suspend fun streamArchive(
        url: String,
        accept: String,
        authHosts: Set<String>,
        sink: (InputStream) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val initial = url.toHttpUrl()
        var current = initial
        var redirects = 0
        while (true) {
            val sameHost = current.host.equals(initial.host, ignoreCase = true)
            val builder = Request.Builder()
                .url(current)
                .header("Accept", accept)
                .header("User-Agent", "GiteaHub")
            if (authHeader != null && (sameHost || authHosts.any { it.equals(current.host, ignoreCase = true) })) {
                authHeader?.let { (name, value) -> builder.header(name, value) }
            }
            if (sameHost) extraHeaders.forEach { (name, value) -> builder.header(name, value) }
            val request = builder.build()
            val response = try {
                noRedirectClient.newCall(request).execute()
            } catch (e: java.io.IOException) {
                throw ForgeException(null, "Network error: ${e.message ?: "could not reach the server"}")
            }
            val location = response.header("Location")
            if (response.isRedirect && location != null) {
                response.close()
                redirects += 1
                if (redirects > 6) throw ForgeException(null, "Too many redirects while downloading the archive.")
                current = current.resolve(location)
                    ?: throw ForgeException(null, "The archive redirect had an invalid location.")
                continue
            }
            response.use { resp ->
                val body = resp.body ?: throw ForgeException(null, "The server returned an empty archive response.")
                if (!resp.isSuccessful) {
                    val bytes = runCatching { readLimited(body.byteStream()) }.getOrDefault(ByteArray(0))
                    checkResponse(resp, bytes)
                }
                body.byteStream().use { input -> sink(input) }
            }
            return@withContext
        }
    }

    private val noRedirectClient: OkHttpClient by lazy {
        client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }

    private fun newRequestBuilder(url: String, accept: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("User-Agent", "GiteaHub")
        authHeader?.let { (name, value) -> builder.header(name, value) }
        extraHeaders.forEach { (name, value) -> builder.header(name, value) }
        return builder
    }

    private fun execute(url: String, accept: String): Response =
        executeRequest(newRequestBuilder(url, accept).build())

    private fun executeRequest(request: Request): Response = try {
        client.newCall(request).execute()
    } catch (e: java.io.IOException) {
        throw ForgeException(null, "Network error: ${e.message ?: "could not reach the server"}")
    }

    private fun readLimited(stream: InputStream): ByteArray {
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > ForgeLimits.MAX_RESPONSE_BYTES) {
                    throw FileTooLargeException(fileSize = null, contentType = null)
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private fun checkResponse(response: Response, body: ByteArray) {
        if (response.isSuccessful) return
        val message = runCatching {
            val parsed = forgeJson.parseToJsonElement(String(body, Charsets.UTF_8))
            (parsed as? JsonObject)?.str("message")
                ?: (parsed as? JsonObject)?.str("error")
        }.getOrNull()
        val code = response.code
        val friendly = when {
            code == 401 -> "Authentication failed or the token has expired."
            code == 403 || code == 429 -> rateLimitMessage(response) ?: (message ?: "Access forbidden (HTTP $code).")
            code == 404 -> "Not found, or this token has no access (HTTP 404)."
            code == 409 -> "Conflict: the file changed on the server since you loaded it. Nothing was overwritten."
            else -> message ?: "Server returned HTTP $code."
        }
        throw ForgeException(code, friendly)
    }

    private fun rateLimitMessage(response: Response): String? {
        val remaining = response.header("X-RateLimit-Remaining")
        if (response.code != 429 && remaining != "0") return null
        val reset = response.header("X-RateLimit-Reset")?.toLongOrNull()
        if (reset == null) return "Rate limit reached. Try again later, or add an account token."
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(reset * 1000))
        return "Rate limit reached. Try again at $time, or add an account token."
    }
}

internal data class FilePayloadResult(val bytes: ByteArray, val contentType: String?)

internal fun parseCommitElement(element: JsonElement): CommitInfo? {
    val obj = element as? JsonObject ?: return null
    val commit = obj.obj("commit") ?: return null
    val sha = obj.str("sha") ?: return null
    val message = commit.str("message") ?: ""
    val author = commit.obj("author")
    val committer = commit.obj("committer")
    val date = parseDate(committer?.str("date"))
        ?: parseDate(author?.str("date"))
        ?: parseDate(obj.str("created"))
        ?: 0L
    val authorName = committer?.str("name")?.takeIf { it.isNotBlank() }
        ?: author?.str("name").orEmpty()
    return CommitInfo(
        sha = sha,
        title = message.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "(no commit message)" },
        authorName = authorName,
        date = date,
        htmlUrl = obj.str("html_url").orEmpty(),
    )
}

internal fun parseRepoSummary(element: JsonElement): RepoCandidate? {
    val obj = element as? JsonObject ?: return null
    val owner = obj.obj("owner")?.str("login") ?: obj.obj("owner")?.str("username") ?: return null
    val name = obj.str("name") ?: return null
    val topics = obj.arr("topics")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
    return RepoCandidate(
        owner = owner,
        repo = name,
        description = obj.str("description").orEmpty(),
        htmlUrl = obj.str("html_url").orEmpty(),
        defaultBranch = obj.str("default_branch")?.takeIf { it.isNotBlank() } ?: "main",
        stars = obj.long("stargazers_count") ?: obj.long("stars_count") ?: 0L,
        forks = obj.long("forks_count") ?: 0L,
        isPrivate = obj.bool("private"),
        isArchived = obj.bool("archived"),
        isFork = obj.bool("fork"),
        isTemplate = obj.bool("template"),
        topics = topics,
        language = obj.str("language")?.takeIf { it.isNotBlank() },
        updatedAt = parseDate(obj.str("pushed_at")) ?: parseDate(obj.str("updated_at")),
    )
}

internal fun parseUser(element: JsonElement): UserSummary? {
    val obj = element as? JsonObject ?: return null
    val login = obj.str("login") ?: obj.str("username") ?: obj.str("full_name")?.substringAfterLast('/') ?: return null
    val type = obj.str("type").orEmpty()
    return UserSummary(
        login = login,
        htmlUrl = obj.str("html_url").orEmpty(),
        avatarUrl = obj.str("avatar_url"),
        type = type.ifBlank { "User" },
        isOrganization = type.equals("Organization", ignoreCase = true) || obj.bool("is_organization"),
    )
}
