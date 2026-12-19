package org.pianojockl.giteahub.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.data.cache.DirectoryCacheCodec
import org.pianojockl.giteahub.data.db.DirectoryCacheEntity
import org.pianojockl.giteahub.data.db.FavoriteDao
import org.pianojockl.giteahub.data.db.FavoriteEntity
import org.pianojockl.giteahub.data.db.FileCacheEntity
import org.pianojockl.giteahub.data.db.GiteaHubDatabase
import org.pianojockl.giteahub.data.db.PathDateEntity
import org.pianojockl.giteahub.data.forge.ForgeApi
import org.pianojockl.giteahub.data.forge.ForgeApiFactory
import org.pianojockl.giteahub.data.forge.ForgeException
import org.pianojockl.giteahub.data.forge.ForgeLimits
import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.FileSortField
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.RefInfo
import org.pianojockl.giteahub.data.model.RefSet
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepoRef
import org.pianojockl.giteahub.data.model.SortDirection
import org.pianojockl.giteahub.data.settings.CredentialCipher
import java.io.InputStream
import java.util.Locale

data class EntryDatesResult(
    val dates: Map<String, Long>,
    val error: String?,
)

/** Local favorites, persistent caches and every read operation against the forges. */
class RepositoryStore(
    private val database: GiteaHubDatabase,
    private val accounts: AccountRepository,
    private val apiFactory: ForgeApiFactory,
) {
    private val favoriteDao: FavoriteDao = database.favoriteDao()
    private val cacheDao = database.cacheDao()

    val favorites: Flow<List<Favorite>> = favoriteDao.observeAll().map { list ->
        sortFavorites(list.map { it.toFavorite() })
    }

    fun observeFavorite(id: Long): Flow<Favorite?> =
        favoriteDao.observeById(id).map { it?.toFavorite() }

    suspend fun favorite(id: Long): Favorite? = withContext(Dispatchers.IO) {
        favoriteDao.getById(id)?.toFavorite()
    }

    suspend fun addFavorite(input: String, accountId: Long?): Result<Favorite> =
        withContext(Dispatchers.IO) {
            runCatching {
                val account = accountId?.let { id ->
                    accounts.account(id) ?: throw IllegalArgumentException("The selected account no longer exists.")
                }
                val parsed = RepoUrlParser.parse(input, account)
                val key = repoKey(parsed.kind, parsed.serverUrl, parsed.owner, parsed.repo)
                if (favoriteDao.getByKey(key) != null) {
                    throw IllegalArgumentException("This repository is already in your favorites.")
                }
                val api = if (account != null) {
                    val token = accounts.tokenFor(account.id)
                        ?: throw IllegalStateException("Could not unlock this account's token.")
                    apiFactory.create(parsed.kind, parsed.serverUrl, token)
                } else {
                    apiFactory.create(parsed.kind, parsed.serverUrl, null)
                }
                val ref = RepoRef(parsed.kind, parsed.serverUrl, parsed.owner, parsed.repo)
                val info = api.getRepository(ref)
                val commitResult = runCatching { api.getLatestCommit(ref, info.defaultBranch) }
                val commit = commitResult.getOrNull()
                val now = System.currentTimeMillis()
                val entity = FavoriteEntity(
                    kind = parsed.kind.name,
                    serverUrl = parsed.serverUrl,
                    owner = parsed.owner,
                    repo = parsed.repo,
                    repoKey = key,
                    accountId = account?.id,
                    description = info.description,
                    defaultBranch = info.defaultBranch,
                    htmlUrl = info.htmlUrl,
                    updatedAt = info.updatedAt,
                    lastCommitAt = commit?.date,
                    lastCommitSha = commit?.sha,
                    lastCommitTitle = commit?.title,
                    lastCommitAuthor = commit?.authorName,
                    fetchedAt = now,
                    lastError = commitResult.exceptionOrNull()?.let { friendlyMessage(it) },
                    addedAt = now,
                    sizeKb = info.sizeKb,
                )
                val id = favoriteDao.insert(entity)
                favoriteDao.getById(id)?.toFavorite()
                    ?: throw IllegalStateException("Could not save the favorite.")
            }
        }

    suspend fun removeFavorite(id: Long) = withContext(Dispatchers.IO) {
        cacheDao.deleteDirectoriesForFavorite(id)
        cacheDao.deletePathDatesForFavorite(id)
        cacheDao.deleteFilesForFavorite(id)
        favoriteDao.deleteById(id)
    }

    /**
     * Refreshes latest-commit metadata for all favorites (or the given IDs).
     * Returns the number of repositories that failed; cached values are kept on failure.
     */
    suspend fun refresh(
        ids: Set<Long>? = null,
        onlyStale: Boolean = false,
    ): Int = coroutineScope {
        val now = System.currentTimeMillis()
        val targets = favoriteDao.getAll().filter { favorite ->
            val idMatch = ids == null || favorite.id in ids
            val stale = now - favorite.fetchedAt >= STALE_AFTER_MS
            idMatch && (!onlyStale || stale)
        }
        val semaphore = Semaphore(6)
        targets.map { favorite ->
            async(Dispatchers.IO) {
                semaphore.withPermit { refreshOne(favorite.id) != null }
            }
        }.awaitAll().count { it }
    }

    private suspend fun refreshOne(id: Long): String? {
        val favorite = favoriteDao.getById(id) ?: return "Favorite not found."
        return try {
            val api = apiFor(favorite)
            val ref = favorite.toRef()
            // Tolerate a metadata failure: the commit lookup below still decides success.
            val info = runCatching { api.getRepository(ref) }.getOrNull()
            val branch = info?.defaultBranch ?: favorite.defaultBranch
            val commit = api.getLatestCommit(ref, branch)
            val now = System.currentTimeMillis()
            val withMetadata = if (info != null) {
                favorite.copy(
                    description = info.description,
                    defaultBranch = branch,
                    htmlUrl = info.htmlUrl,
                    updatedAt = info.updatedAt ?: favorite.updatedAt,
                    sizeKb = info.sizeKb,
                )
            } else {
                favorite.copy(defaultBranch = branch)
            }
            val updated = if (commit != null) {
                withMetadata.copy(
                    lastCommitAt = commit.date,
                    lastCommitSha = commit.sha,
                    lastCommitTitle = commit.title,
                    lastCommitAuthor = commit.authorName,
                    fetchedAt = now,
                    lastError = null,
                )
            } else {
                withMetadata.copy(fetchedAt = now, lastError = null)
            }
            favoriteDao.update(updated)
            null
        } catch (e: Exception) {
            val message = friendlyMessage(e)
            favoriteDao.update(favorite.copy(lastError = message))
            message
        }
    }

    /**
     * Returns a directory listing. Fresh cache entries (10 minutes) are served without
     * network traffic; expired cache entries are used as a fallback if the network fails.
     */
    suspend fun listDirectory(
        favoriteId: Long,
        path: String,
        refName: String,
        forceRefresh: Boolean = false,
    ): List<RepoEntry> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cachedEntity = cacheDao.getDirectory(favoriteId, refName, path)
        val cachedEntries = cachedEntity?.entriesJson?.let { DirectoryCacheCodec.decode(it) }
        if (!forceRefresh && cachedEntity != null && cachedEntries != null &&
            now - cachedEntity.fetchedAt < DIRECTORY_TTL_MS
        ) {
            return@withContext cachedEntries
        }
        try {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val entries = apiFor(favorite).listDirectory(favorite.toRef(), refName, path)
            cacheDao.putDirectory(
                DirectoryCacheEntity(
                    favoriteId = favoriteId,
                    ref = refName,
                    path = path,
                    entriesJson = DirectoryCacheCodec.encode(entries),
                    fetchedAt = now,
                ),
            )
            entries
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!forceRefresh && cachedEntries != null && canFallbackToStale(e)) cachedEntries else throw e
        }
    }

    /**
     * Returns file bytes up to the preview cap. Fresh cache entries (30 minutes) are
     * served without network traffic; stale cache entries are used if the network fails.
     */
    suspend fun readFile(
        favoriteId: Long,
        path: String,
        refName: String,
        forceRefresh: Boolean = false,
    ): FilePayload = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cacheDao.getFile(favoriteId, refName, path)
        if (!forceRefresh && cached != null && now - cached.fetchedAt < FILE_TTL_MS) {
            cacheDao.touchFile(favoriteId, refName, path, now)
            return@withContext FilePayload(path, cached.bytes, cached.contentType)
        }
        try {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val payload = apiFor(favorite).getFileBytes(favorite.toRef(), refName, path)
            cacheDao.putFile(
                FileCacheEntity(
                    favoriteId = favoriteId,
                    ref = refName,
                    path = path,
                    bytes = payload.bytes,
                    contentType = payload.contentType,
                    size = payload.bytes.size.toLong(),
                    fetchedAt = now,
                    lastAccessedAt = now,
                ),
            )
            trimFileCache()
            payload
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!forceRefresh && cached != null && canFallbackToStale(e)) {
                cacheDao.touchFile(favoriteId, refName, path, now)
                FilePayload(path, cached.bytes, cached.contentType)
            } else {
                throw e
            }
        }
    }

    private suspend fun trimFileCache() {
        val files = cacheDao.allFiles()
        var total = files.sumOf { it.size }
        for (file in files) {
            if (total <= FILE_CACHE_MAX_BYTES) break
            cacheDao.deleteFile(file.favoriteId, file.ref, file.path)
            total -= file.size
        }
    }

    /** Streams a file of any size to [sink] on an IO thread, bypassing the preview cache. */
    suspend fun streamFile(
        favoriteId: Long,
        refName: String,
        path: String,
        sink: (InputStream) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val favorite = favoriteDao.getById(favoriteId)
            ?: throw ForgeException(null, "This favorite no longer exists.")
        apiFor(favorite).streamFile(favorite.toRef(), refName, path, sink)
    }

    /** Returns the root README, preferring Markdown-named files. */
    suspend fun findReadme(
        favoriteId: Long,
        refName: String,
        forceRefresh: Boolean = false,
    ): Pair<String, ByteArray>? {
        val entries = listDirectory(favoriteId, "", refName, forceRefresh)
        val candidates = listOf("readme.md", "readme.markdown", "readme", "readme.txt", "readme.mdown")
        val match = candidates.firstNotNullOfOrNull { name ->
            entries.firstOrNull { !it.isDirectory && it.name.lowercase(Locale.ROOT) == name }
        } ?: return null
        val payload = readFile(favoriteId, match.path, refName, forceRefresh)
        return match.name to payload.bytes
    }

    suspend fun listRefs(favoriteId: Long): RefSet = withContext(Dispatchers.IO) {
        val favorite = favoriteDao.getById(favoriteId)
            ?: throw ForgeException(null, "This favorite no longer exists.")
        val refs = apiFor(favorite).listRefs(favorite.toRef())
        val branches = refs.branches
            .distinctBy { it.name }
            .map { it.copy(isDefault = it.name == favorite.defaultBranch) }
            .sortedWith(
                compareByDescending<RefInfo> { it.isDefault }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
        val tags = refs.tags.distinctBy { it.name }.sortedBy { it.name.lowercase(Locale.ROOT) }
        RefSet(branches = branches, tags = tags)
    }

    suspend fun listCommits(
        favoriteId: Long,
        refName: String,
        page: Int,
        perPage: Int = ForgeLimits.COMMITS_PER_PAGE,
    ): List<CommitInfo> = withContext(Dispatchers.IO) {
        val favorite = favoriteDao.getById(favoriteId)
            ?: throw ForgeException(null, "This favorite no longer exists.")
        apiFor(favorite).listCommits(favorite.toRef(), refName, page, perPage)
    }

    suspend fun getCommitDetail(favoriteId: Long, sha: String): CommitDetail =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            apiFor(favorite).getCommit(favorite.toRef(), sha)
        }

    /**
     * Fetches last-commit dates for directory entries. Dates are cached persistently
     * for seven days; missing or expired entries are refreshed. A signed-in GitHub
     * account uses a batched GraphQL query, other accounts use cached REST lookups.
     */
    suspend fun entryDates(
        favoriteId: Long,
        refName: String,
        entries: List<RepoEntry>,
        forceRefresh: Boolean = false,
    ): EntryDatesResult = withContext(Dispatchers.IO) {
        if (entries.isEmpty()) return@withContext EntryDatesResult(emptyMap(), null)
        val now = System.currentTimeMillis()

        val cachedByPath = mutableMapOf<String, PathDateEntity>()
        for (chunk in entries.map { it.path }.distinct().chunked(400)) {
            cacheDao.getPathDates(favoriteId, refName, chunk).forEach { cachedByPath[it.path] = it }
        }

        val dates = mutableMapOf<String, Long>()
        val staleFallback = mutableMapOf<String, Long?>()
        val toFetch = mutableListOf<RepoEntry>()
        val seen = mutableSetOf<String>()
        for (entry in entries) {
            if (!seen.add(entry.path)) continue
            val cached = cachedByPath[entry.path]
            if (cached != null) {
                staleFallback[entry.path] = cached.lastModifiedAt
                if (!forceRefresh && now - cached.fetchedAt < PATH_DATE_TTL_MS) {
                    cached.lastModifiedAt?.let { dates[entry.path] = it }
                    continue
                }
            }
            toFetch += entry
        }
        if (toFetch.isEmpty()) return@withContext EntryDatesResult(dates, null)

        val favorite = favoriteDao.getById(favoriteId)
            ?: throw ForgeException(null, "This favorite no longer exists.")
        val api = apiFor(favorite)
        val ref = favorite.toRef()

        val batch: Map<String, Long?>? = try {
            api.getPathsLastModified(ref, refName, toFetch.map { it.path })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Fall through to per-path lookups, which have their own error reporting.
            null
        }

        val outcomes: List<Result<Long?>> = if (batch != null) {
            toFetch.map { entry -> Result.success(batch[entry.path]) }
        } else {
            val semaphore = Semaphore(6)
            coroutineScope {
                toFetch.map { entry ->
                    async {
                        semaphore.withPermit {
                            try {
                                Result.success(api.getPathLastModified(ref, refName, entry.path))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        val newCache = mutableListOf<PathDateEntity>()
        var firstError: Throwable? = null
        toFetch.forEachIndexed { index, entry ->
            val outcome = outcomes[index]
            if (outcome.isSuccess) {
                val value = outcome.getOrNull()
                newCache += PathDateEntity(
                    favoriteId = favoriteId,
                    ref = refName,
                    path = entry.path,
                    lastModifiedAt = value,
                    fetchedAt = now,
                )
                if (value != null) dates[entry.path] = value
            } else {
                if (firstError == null) firstError = outcome.exceptionOrNull()
                staleFallback[entry.path]?.let { dates[entry.path] = it }
            }
        }
        if (newCache.isNotEmpty()) cacheDao.putPathDates(newCache)

        val error = firstError?.let { failure ->
            val message = friendlyMessage(failure)
            if (dates.isEmpty()) {
                message
            } else {
                "Some modification dates could not be refreshed: $message"
            }
        }
        EntryDatesResult(dates, error)
    }

    suspend fun importStars(accountId: Long): Result<List<RepoCandidate>> =
        importCandidates(accountId) { api -> api.listStarred() }

    suspend fun importAccountRepos(accountId: Long): Result<List<RepoCandidate>> =
        importCandidates(accountId) { api -> api.listAccountRepos() }

    private suspend fun importCandidates(
        accountId: Long,
        fetch: suspend (ForgeApi) -> List<RepoCandidate>,
    ): Result<List<RepoCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            val entity = database.accountDao().getById(accountId)
                ?: throw IllegalArgumentException("The selected account no longer exists.")
            val token = runCatching { CredentialCipher.decrypt(entity.encryptedToken) }
                .getOrElse { throw IllegalStateException("Could not unlock this account's token.") }
            val kind = ForgeKind.fromName(entity.kind)
            val api = apiFactory.create(kind, entity.serverUrl, token)
            fetch(api).distinctBy { "${it.owner.lowercase(Locale.ROOT)}/${it.repo.lowercase(Locale.ROOT)}" }
                .sortedWith(compareBy({ it.owner.lowercase(Locale.ROOT) }, { it.repo.lowercase(Locale.ROOT) }))
        }
    }

    suspend fun isFavorite(input: String, accountId: Long?): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val account = accountId?.let { accounts.account(it) }
            val parsed = RepoUrlParser.parse(input, account)
            favoriteDao.getByKey(repoKey(parsed.kind, parsed.serverUrl, parsed.owner, parsed.repo)) != null
        }.getOrDefault(false)
    }

    private suspend fun apiFor(favorite: FavoriteEntity): ForgeApi {
        val kind = ForgeKind.fromName(favorite.kind)
        val accountId = favorite.accountId
        if (accountId == null) {
            // Public favorites automatically use a connected account for the same forge
            // and server: this raises GitHub's rate limit and enables batched GraphQL dates.
            val matching = database.accountDao().findMatching(kind.name, favorite.serverUrl)
            val token = matching?.let { entity ->
                runCatching { CredentialCipher.decrypt(entity.encryptedToken) }.getOrNull()
            }
            return apiFactory.create(kind, favorite.serverUrl, token)
        }
        val entity = database.accountDao().getById(accountId)
            ?: throw ForgeException(
                null,
                "The account used by this favorite was removed. Remove the favorite and add it again with an account.",
            )
        val token = runCatching { CredentialCipher.decrypt(entity.encryptedToken) }
            .getOrElse { throw ForgeException(null, "Could not unlock this account's token.") }
        return apiFactory.create(kind, favorite.serverUrl, token)
    }

    private fun FavoriteEntity.toRef() = RepoRef(
        kind = ForgeKind.fromName(kind),
        serverUrl = serverUrl,
        owner = owner,
        repo = repo,
    )

    companion object {
        const val STALE_AFTER_MS = 15 * 60 * 1000L
        const val DIRECTORY_TTL_MS = 10 * 60 * 1000L
        const val FILE_TTL_MS = 30 * 60 * 1000L
        const val PATH_DATE_TTL_MS = 7 * 24 * 60 * 60 * 1000L
        const val FILE_CACHE_MAX_BYTES = 64L * 1024 * 1024

        fun repoKey(kind: ForgeKind, serverUrl: String, owner: String, repo: String): String =
            listOf(kind.name, serverUrl, owner, repo).joinToString("|") { it.lowercase(Locale.ROOT) }
    }
}

/** Stale cache fallback is for network/rate-limit/server failures, not missing or unauthorised resources. */
private fun canFallbackToStale(error: Throwable): Boolean =
    error !is ForgeException || (error.statusCode != 401 && error.statusCode != 404)

fun sortFavorites(
    favorites: List<Favorite>,
    field: FileSortField = FileSortField.LAST_MODIFIED,
    direction: SortDirection = SortDirection.DESCENDING,
): List<Favorite> {
    val order = if (direction == SortDirection.ASCENDING) 1 else -1
    return favorites.sortedWith { a, b ->
        val primary = when (field) {
            FileSortField.NAME -> order * compareFavoriteNames(a, b)
            FileSortField.SIZE -> order * a.sizeKb.compareTo(b.sizeKb)
            FileSortField.LAST_MODIFIED -> order * a.sortTimestamp.compareTo(b.sortTimestamp)
        }
        if (primary != 0) primary else compareFavoriteNames(a, b)
    }
}

private fun compareFavoriteNames(a: Favorite, b: Favorite): Int {
    val left = "${a.owner}/${a.repo}".lowercase(Locale.ROOT)
    val right = "${b.owner}/${b.repo}".lowercase(Locale.ROOT)
    val folded = left.compareTo(right)
    return if (folded != 0) folded else "${a.owner}/${a.repo}".compareTo("${b.owner}/${b.repo}")
}

fun friendlyMessage(error: Throwable): String = when (error) {
    is ForgeException -> error.message ?: "Request failed."
    is IllegalArgumentException -> error.message ?: "Invalid input."
    is IllegalStateException -> error.message ?: "Something went wrong."
    else -> error.message?.takeIf { it.isNotBlank() } ?: "Request failed."
}

internal fun FavoriteEntity.toFavorite(): Favorite = Favorite(
    id = id,
    kind = ForgeKind.fromName(kind),
    serverUrl = serverUrl,
    owner = owner,
    repo = repo,
    accountId = accountId,
    description = description,
    defaultBranch = defaultBranch,
    htmlUrl = htmlUrl,
    updatedAt = updatedAt,
    lastCommitAt = lastCommitAt,
    lastCommitSha = lastCommitSha,
    lastCommitTitle = lastCommitTitle,
    lastCommitAuthor = lastCommitAuthor,
    fetchedAt = fetchedAt,
    lastError = lastError,
    addedAt = addedAt,
    sizeKb = sizeKb,
)
