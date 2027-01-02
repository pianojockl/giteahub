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
import org.pianojockl.giteahub.data.cache.CommitCacheCodec
import org.pianojockl.giteahub.data.cache.DirectoryCacheCodec
import org.pianojockl.giteahub.data.db.CommitCacheEntity
import org.pianojockl.giteahub.data.db.CommitDetailCacheEntity
import org.pianojockl.giteahub.data.db.DirectoryCacheEntity
import org.pianojockl.giteahub.data.db.EditDraftEntity
import org.pianojockl.giteahub.data.db.FavoriteDao
import org.pianojockl.giteahub.data.db.FavoriteEntity
import org.pianojockl.giteahub.data.db.FileCacheEntity
import org.pianojockl.giteahub.data.db.GiteaHubDatabase
import org.pianojockl.giteahub.data.db.PathDateEntity
import org.pianojockl.giteahub.data.db.TreeCacheEntity
import org.pianojockl.giteahub.data.forge.AuthoringLimits
import org.pianojockl.giteahub.data.forge.EditLimits
import org.pianojockl.giteahub.data.forge.FileTooLargeException
import org.pianojockl.giteahub.data.forge.ForgeApi
import org.pianojockl.giteahub.data.forge.ForgeApiFactory
import org.pianojockl.giteahub.data.forge.ForgeException
import org.pianojockl.giteahub.data.forge.ForgeLimits
import org.pianojockl.giteahub.data.forge.enc
import org.pianojockl.giteahub.data.forge.encPath
import org.pianojockl.giteahub.data.forge.encodeBase64Utf8
import org.pianojockl.giteahub.data.model.*
import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.EditCommitResult
import org.pianojockl.giteahub.data.model.EditDraft
import org.pianojockl.giteahub.data.model.EditableFile
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.FilePayload
import org.pianojockl.giteahub.data.model.FileSortField
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.ForgeUrls
import org.pianojockl.giteahub.data.model.OfflineStatus
import org.pianojockl.giteahub.data.model.RefInfo
import org.pianojockl.giteahub.data.model.RefKind
import org.pianojockl.giteahub.data.model.RefSet
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepoRef
import org.pianojockl.giteahub.data.model.RepoSortField
import org.pianojockl.giteahub.data.model.SortDirection
import org.pianojockl.giteahub.data.model.TreeListing
import org.pianojockl.giteahub.data.offline.OfflineStore
import org.pianojockl.giteahub.data.offline.SnapshotFile
import org.pianojockl.giteahub.data.settings.CredentialCipher
import java.io.InputStream
import java.util.Locale

data class EntryDatesResult(
    val dates: Map<String, Long>,
    val error: String?,
)

/** Local favorites, persistent caches, offline snapshots and all forge reads/writes. */
class RepositoryStore(
    private val database: GiteaHubDatabase,
    private val accounts: AccountRepository,
    private val apiFactory: ForgeApiFactory,
    private val offline: OfflineStore,
    private val fileCache: FileCacheStore,
    private val settings: org.pianojockl.giteahub.data.settings.SettingsRepository,
) : IssuesRepository, NotificationsRepository, ProfileRepository {
    private val favoriteDao: FavoriteDao = database.favoriteDao()
    private val cacheDao = database.cacheDao()
    private val offlineDao = database.offlineDao()
    private val draftDao = database.draftDao()
    private val knownTags = mutableMapOf<Long, Set<String>>()
    private val directoryOrigins = java.util.concurrent.ConcurrentHashMap<String, DataOrigin>()

    private fun directoryKey(favoriteId: Long, refName: String, path: String): String =
        "$favoriteId|$refName|$path"

    /** Where the most recent directory listing for [path] at [refName] came from. */
    fun directoryOrigin(favoriteId: Long, refName: String, path: String): DataOrigin? =
        directoryOrigins[directoryKey(favoriteId, refName, path)]

    private suspend fun deleteFileCacheForFavorite(favoriteId: Long) {
        cacheDao.filesForFavorite(favoriteId).forEach { fileCache.delete(it.fileKey) }
        cacheDao.deleteFilesForFavorite(favoriteId)
    }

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
                    stars = info.stars,
                    forks = info.forks,
                )
                val id = favoriteDao.insert(entity)
                favoriteDao.getById(id)?.toFavorite()
                    ?: throw IllegalStateException("Could not save the favorite.")
            }
        }

    /** Re-inserts a just-removed favorite (used by the Undo snackbar). */
    /** Resolves a repository URL to a local favorite when one exists. */
    suspend fun findFavoriteByUrl(input: String): Favorite? = withContext(Dispatchers.IO) {
        val parsed = runCatching { RepoUrlParser.parse(input, null) }.getOrNull() ?: return@withContext null
        val key = repoKey(parsed.kind, parsed.serverUrl, parsed.owner, parsed.repo)
        favoriteDao.getByKey(key)?.toFavorite()
    }

    suspend fun restoreFavorite(favorite: Favorite): Result<Favorite> = withContext(Dispatchers.IO) {
        runCatching {
            val key = repoKey(favorite.kind, favorite.serverUrl, favorite.owner, favorite.repo)
            favoriteDao.getByKey(key)?.let { return@runCatching it.toFavorite() }
            val entity = FavoriteEntity(
                kind = favorite.kind.name,
                serverUrl = favorite.serverUrl,
                owner = favorite.owner,
                repo = favorite.repo,
                repoKey = key,
                accountId = favorite.accountId,
                description = favorite.description,
                defaultBranch = favorite.defaultBranch,
                htmlUrl = favorite.htmlUrl,
                updatedAt = favorite.updatedAt,
                lastCommitAt = favorite.lastCommitAt,
                lastCommitSha = favorite.lastCommitSha,
                lastCommitTitle = favorite.lastCommitTitle,
                lastCommitAuthor = favorite.lastCommitAuthor,
                fetchedAt = favorite.fetchedAt,
                lastError = favorite.lastError,
                addedAt = favorite.addedAt,
                sizeKb = favorite.sizeKb,
                stars = favorite.stars,
                forks = favorite.forks,
            )
            val id = favoriteDao.insert(entity)
            favoriteDao.getById(id)?.toFavorite() ?: error("Could not restore the favorite.")
        }
    }

    suspend fun removeFavorite(id: Long) = withContext(Dispatchers.IO) {
        offline.removeSnapshot(id)
        cacheDao.deleteDirectoriesForFavorite(id)
        cacheDao.deletePathDatesForFavorite(id)
        deleteFileCacheForFavorite(id)
        cacheDao.deleteCommitPagesForFavorite(id)
        cacheDao.deleteCommitDetailsForFavorite(id)
        cacheDao.deleteTreeForFavorite(id)
        knownTags.remove(id)
        draftDao.deleteForFavorite(id)
        favoriteDao.deleteById(id)
    }

    /**
     * Refreshes latest-commit and repository metadata for all favorites (or the given IDs).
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
                    stars = info.stars,
                    forks = info.forks,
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

    // ---------------------------------------------------------------------
    // Directory listing, file reading and streaming
    // ---------------------------------------------------------------------

    /**
     * Returns a directory listing. Offline, a matching snapshot is used directly.
     * Online, fresh cache entries (10 minutes) are used; expired cache and snapshot
     * entries are fallbacks if the network fails.
     */
    suspend fun listDirectory(
        favoriteId: Long,
        path: String,
        refName: String,
        forceRefresh: Boolean = false,
    ): List<RepoEntry> = withContext(Dispatchers.IO) {
        val originKey = directoryKey(favoriteId, refName, path)
        fun record(origin: DataOrigin): DataOrigin {
            directoryOrigins[originKey] = origin
            return origin
        }
        if (!offline.isNetworkAvailable()) {
            offline.listDirectory(favoriteId, refName, path)?.let {
                record(DataOrigin.SNAPSHOT)
                return@withContext it
            }
        }
        val now = System.currentTimeMillis()
        val cachedEntity = cacheDao.getDirectory(favoriteId, refName, path)
        val cachedEntries = cachedEntity?.entriesJson?.let { DirectoryCacheCodec.decode(it) }
        if (!forceRefresh && cachedEntity != null && cachedEntries != null &&
            now - cachedEntity.fetchedAt < DIRECTORY_TTL_MS
        ) {
            record(DataOrigin.FRESH_CACHE)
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
            record(DataOrigin.NETWORK)
            entries
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!forceRefresh && cachedEntries != null && canFallbackToStale(e)) {
                record(DataOrigin.STALE_CACHE)
                cachedEntries
            } else {
                if (!forceRefresh) {
                    offline.listDirectory(favoriteId, refName, path)?.let {
                        record(DataOrigin.SNAPSHOT)
                        return@withContext it
                    }
                }
                throw e
            }
        }
    }

    /** Returns the recursive file tree, cached persistently for 10 minutes with offline fallback. */
    suspend fun listTree(
        favoriteId: Long,
        refName: String,
        forceRefresh: Boolean = false,
    ): TreeListing = withContext(Dispatchers.IO) {
        if (!offline.isNetworkAvailable()) {
            offline.listTree(favoriteId, refName)?.let { return@withContext it }
        }
        val now = System.currentTimeMillis()
        val cached = cacheDao.getTree(favoriteId, refName)
        val cachedListing = cached?.let { entity ->
            DirectoryCacheCodec.decode(entity.entriesJson)?.let { entries ->
                TreeListing(entries = entries, truncated = entity.truncated)
            }
        }
        if (!forceRefresh && cached != null && cachedListing != null && now - cached.fetchedAt < TREE_TTL_MS) {
            return@withContext cachedListing
        }
        try {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val listing = apiFor(favorite).listTree(favorite.toRef(), refName)
            cacheDao.putTree(
                TreeCacheEntity(
                    favoriteId = favoriteId,
                    ref = refName,
                    entriesJson = DirectoryCacheCodec.encode(listing.entries),
                    truncated = listing.truncated,
                    fetchedAt = now,
                ),
            )
            listing
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!forceRefresh && cachedListing != null && canFallbackToStale(e)) {
                cachedListing
            } else {
                if (!forceRefresh) {
                    offline.listTree(favoriteId, refName)?.let { return@withContext it }
                }
                throw e
            }
        }
    }

    /**
     * Returns file bytes up to the preview cap. Offline, a matching snapshot file is
     * used directly. Online, cached files (30 minutes) are used with stale/snapshot
     * fallback when the network fails.
     */
    suspend fun readFile(
        favoriteId: Long,
        path: String,
        refName: String,
        forceRefresh: Boolean = false,
    ): FilePayload = withContext(Dispatchers.IO) {
        if (!offline.isNetworkAvailable()) {
            when (val local = offline.readFile(favoriteId, refName, path)) {
                is SnapshotFile.Found -> return@withContext FilePayload(path, local.bytes, null)
                is SnapshotFile.TooLarge -> throw FileTooLargeException(local.size, null)
                SnapshotFile.Missing, null -> Unit
            }
        }
        val now = System.currentTimeMillis()
        val cached = cacheDao.getFile(favoriteId, refName, path)
        val cachedBytes = cached?.let { meta -> fileCache.read(meta.fileKey) }
        if (cached != null && cachedBytes == null) {
            // The cache file was evicted or cleared outside the database; drop the stale row.
            cacheDao.deleteFile(favoriteId, refName, path)
        }
        if (!forceRefresh && cached != null && cachedBytes != null && now - cached.fetchedAt < FILE_TTL_MS) {
            cacheDao.touchFile(favoriteId, refName, path, now)
            return@withContext FilePayload(path, cachedBytes, cached.contentType)
        }
        try {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val payload = apiFor(favorite).getFileBytes(favorite.toRef(), refName, path)
            val fileKey = fileCache.keyFor(favoriteId, refName, path)
            if (fileCache.write(fileKey, payload.bytes)) {
                cacheDao.putFile(
                    FileCacheEntity(
                        favoriteId = favoriteId,
                        ref = refName,
                        path = path,
                        fileKey = fileKey,
                        contentType = payload.contentType,
                        size = payload.bytes.size.toLong(),
                        fetchedAt = now,
                        lastAccessedAt = now,
                    ),
                )
                trimFileCache()
            }
            payload
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!forceRefresh && cached != null && cachedBytes != null && canFallbackToStale(e)) {
                cacheDao.touchFile(favoriteId, refName, path, now)
                FilePayload(path, cachedBytes, cached.contentType)
            } else {
                if (!forceRefresh) {
                    when (val local = offline.readFile(favoriteId, refName, path)) {
                        is SnapshotFile.Found -> return@withContext FilePayload(path, local.bytes, null)
                        is SnapshotFile.TooLarge -> throw FileTooLargeException(local.size, null)
                        SnapshotFile.Missing, null -> Unit
                    }
                }
                throw e
            }
        }
    }

    private suspend fun trimFileCache() {
        val files = cacheDao.allFiles()
        var total = files.sumOf { it.size }
        val maxBytes = settings.cacheLimitMb.value.toLong() * 1024 * 1024
        for (file in files) {
            if (total <= maxBytes) break
            cacheDao.deleteFile(file.favoriteId, file.ref, file.path)
            fileCache.delete(file.fileKey)
            total -= file.size
        }
    }

    /** Streams a file of any size to [sink]; offline this reads from the snapshot. */
    suspend fun streamFile(
        favoriteId: Long,
        refName: String,
        path: String,
        sink: (InputStream) -> Unit,
    ) = withContext(Dispatchers.IO) {
        if (!offline.isNetworkAvailable()) {
            if (offline.streamFile(favoriteId, refName, path, sink)) return@withContext
        }
        val favorite = favoriteDao.getById(favoriteId)
            ?: throw ForgeException(null, "This favorite no longer exists.")
        apiFor(favorite).streamFile(favorite.toRef(), refName, path, sink)
    }

    /** Streams a default-branch snapshot archive for WorkManager download. */
    suspend fun streamArchive(
        favoriteId: Long,
        refName: String,
        sink: (InputStream) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val favorite = favoriteDao.getById(favoriteId)
            ?: throw ForgeException(null, "This favorite no longer exists.")
        apiFor(favorite).streamArchive(favorite.toRef(), refName, sink)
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

    // ---------------------------------------------------------------------
    // Refs, history, commit details and last-modified dates
    // ---------------------------------------------------------------------

    suspend fun listRefs(favoriteId: Long): RefSet = withContext(Dispatchers.IO) {
        val favorite = favoriteDao.getById(favoriteId)
            ?: throw ForgeException(null, "This favorite no longer exists.")
        try {
            val refs = apiFor(favorite).listRefs(favorite.toRef())
            val branches = refs.branches
                .distinctBy { it.name }
                .map { it.copy(isDefault = it.name == favorite.defaultBranch) }
                .sortedWith(
                    compareByDescending<RefInfo> { it.isDefault }
                        .thenBy { it.name.lowercase(Locale.ROOT) },
                )
            val tags = refs.tags.distinctBy { it.name }.sortedBy { it.name.lowercase(Locale.ROOT) }
            knownTags[favoriteId] = tags.map { it.name }.toSet()
            RefSet(branches = branches, tags = tags)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val snapshot = offlineDao.get(favoriteId)?.takeIf { it.status == OfflineStatus.READY }
            if (snapshot != null) {
                val branch = RefInfo(
                    name = snapshot.ref,
                    kind = RefKind.BRANCH,
                    sha = snapshot.commitSha.orEmpty(),
                    isDefault = snapshot.ref == favorite.defaultBranch,
                )
                RefSet(branches = listOf(branch), tags = emptyList())
            } else {
                throw e
            }
        }
    }

    suspend fun listCommits(
        favoriteId: Long,
        refName: String,
        page: Int,
        perPage: Int = ForgeLimits.COMMITS_PER_PAGE,
    ): List<CommitInfo> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cacheDao.getCommitPage(favoriteId, refName, page)
        val cachedList = cached?.commitsJson?.let { CommitCacheCodec.decodeCommits(it) }
        if (perPage == ForgeLimits.COMMITS_PER_PAGE && cached != null && cachedList != null &&
            now - cached.fetchedAt < COMMIT_TTL_MS
        ) {
            return@withContext cachedList
        }
        try {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val commits = apiFor(favorite).listCommits(favorite.toRef(), refName, page, perPage)
            if (perPage == ForgeLimits.COMMITS_PER_PAGE) {
                cacheDao.putCommitPage(
                    CommitCacheEntity(
                        favoriteId = favoriteId,
                        ref = refName,
                        page = page,
                        commitsJson = CommitCacheCodec.encodeCommits(commits),
                        fetchedAt = now,
                    ),
                )
            }
            commits
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (cachedList != null) {
                cachedList
            } else {
                val snapshot = offlineDao.get(favoriteId)?.takeIf { it.status == OfflineStatus.READY }
                if (snapshot != null) {
                    if (snapshot.ref == refName) {
                        throw ForgeException(
                            null,
                            "This commit page is not cached for offline use. Load more history once while online.",
                        )
                    } else {
                        throw ForgeException(
                            null,
                            "Offline history is only stored for the snapshot revision (${snapshot.ref}).",
                        )
                    }
                }
                throw e
            }
        }
    }

    /** Prefetches and caches the newest [pages] of commit history for offline History. */
    suspend fun prefetchCommits(favoriteId: Long, refName: String, pages: Int) =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId) ?: return@withContext
            val api = apiFor(favorite)
            val ref = favorite.toRef()
            val fetched = mutableListOf<Pair<Int, List<CommitInfo>>>()
            for (page in 1..pages) {
                val commits = api.listCommits(ref, refName, page, ForgeLimits.COMMITS_PER_PAGE)
                fetched += page to commits
                if (commits.size < ForgeLimits.COMMITS_PER_PAGE) break
            }
            val now = System.currentTimeMillis()
            cacheDao.deleteCommitPagesForFavorite(favoriteId)
            fetched.forEach { (page, commits) ->
                cacheDao.putCommitPage(
                    CommitCacheEntity(
                        favoriteId = favoriteId,
                        ref = refName,
                        page = page,
                        commitsJson = CommitCacheCodec.encodeCommits(commits),
                        fetchedAt = now,
                    ),
                )
            }
        }

    suspend fun getCommitDetail(favoriteId: Long, sha: String): CommitDetail =
        withContext(Dispatchers.IO) {
            val cached = cacheDao.getCommitDetail(favoriteId, sha)
            val cachedDetail = cached?.detailJson?.let { CommitCacheCodec.decodeCommitDetail(it) }
            if (cachedDetail != null) return@withContext cachedDetail
            try {
                val favorite = favoriteDao.getById(favoriteId)
                    ?: throw ForgeException(null, "This favorite no longer exists.")
                val detail = apiFor(favorite).getCommit(favorite.toRef(), sha)
                cacheDao.putCommitDetail(
                    CommitDetailCacheEntity(
                        favoriteId = favoriteId,
                        sha = sha,
                        detailJson = CommitCacheCodec.encodeCommitDetail(detail),
                        fetchedAt = System.currentTimeMillis(),
                    ),
                )
                detail
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (offlineDao.get(favoriteId)?.status == OfflineStatus.READY) {
                    throw ForgeException(
                        null,
                        "This commit diff is not cached yet. Open it once while online to read it offline.",
                    )
                }
                throw e
            }
        }

    /** Commits touching one file path (not cached: shown in the file-scoped history screen). */
    suspend fun listCommitsForPath(
        favoriteId: Long,
        refName: String,
        path: String,
        page: Int,
        perPage: Int = ForgeLimits.COMMITS_PER_PAGE,
    ): List<CommitInfo> = withContext(Dispatchers.IO) {
        try {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            apiFor(favorite).listCommitsForPath(favorite.toRef(), refName, path, page, perPage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (offlineDao.get(favoriteId)?.status == OfflineStatus.READY) {
                throw ForgeException(
                    null,
                    "File history is not cached for offline use. Open it while online once to view it.",
                )
            }
            throw e
        }
    }

    /** Web URL for a file at a branch/tag, or null if the favorite no longer exists. */
    suspend fun fileWebUrl(favoriteId: Long, ref: String, path: String): String? =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId) ?: return@withContext null
            val kind = ForgeKind.fromName(favorite.kind)
            val refKind = if (ref == favorite.defaultBranch) {
                RefKind.BRANCH
            } else {
                val tags = knownTags[favoriteId] ?: runCatching {
                    listRefs(favoriteId).tags.map { it.name }.toSet()
                }.getOrNull()?.also { knownTags[favoriteId] = it }
                if (tags?.contains(ref) == true) RefKind.TAG else RefKind.BRANCH
            }
            val encodedRef = encPath(ref)
            val encodedPath = encPath(path)
            when (kind) {
                ForgeKind.GITHUB -> {
                    val base = favorite.htmlUrl.trimEnd('/').ifBlank {
                        "${ForgeUrls.GITHUB_SERVER}/${enc(favorite.owner)}/${enc(favorite.repo)}"
                    }
                    "$base/blob/$encodedRef/$encodedPath"
                }
                ForgeKind.GITEA -> {
                    val base = favorite.serverUrl.trimEnd('/')
                    val ownerRepo = "${enc(favorite.owner)}/${enc(favorite.repo)}"
                    val prefix = if (refKind == RefKind.TAG) "tag" else "branch"
                    "$base/$ownerRepo/src/$prefix/$encodedRef/$encodedPath"
                }
            }
        }

    suspend fun latestCommit(favoriteId: Long, refName: String): CommitInfo? =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            apiFor(favorite).getLatestCommit(favorite.toRef(), refName)
        }

    /**
     * Fetches last-commit dates for directory entries. Cached dates never expire on a
     * timer: they are used until an explicit refresh (forceRefresh) loads replacements,
     * and failed refreshes keep the previous dates. Only paths without a cache entry
     * are fetched automatically. A signed-in GitHub account uses a batched GraphQL
     * query, other accounts use cached REST lookups.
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

        if (!offline.isNetworkAvailable()) {
            val local = offline.entryDates(favoriteId, refName, entries)
            if (local != null) {
                val merged = mutableMapOf<String, Long>()
                for (entry in entries) {
                    val cachedDate = cachedByPath[entry.path]?.lastModifiedAt
                    val localDate = local[entry.path]
                    if (cachedDate != null) {
                        merged[entry.path] = cachedDate
                    } else if (localDate != null) {
                        merged[entry.path] = localDate
                    }
                }
                return@withContext EntryDatesResult(merged, null)
            }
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
                // Cached dates stay valid until an explicit refresh replaces them.
                // Only paths that have never been cached are fetched automatically.
                if (!forceRefresh) {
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

    // ---------------------------------------------------------------------
    // Account repository lists
    // ---------------------------------------------------------------------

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

    // ---------------------------------------------------------------------
    // Opt-in editing (write token, drafts, conflict-safe commit)
    // ---------------------------------------------------------------------

    /** True when the favorite's account has an opt-in write token configured. */
    override suspend fun canEdit(favoriteId: Long): Boolean = withContext(Dispatchers.IO) {
        val favorite = favoriteDao.getById(favoriteId) ?: return@withContext false
        val account = accountForFavorite(favorite) ?: return@withContext false
        accounts.writeTokenFor(account.id) != null
    }

    private suspend fun accountForFavorite(favorite: FavoriteEntity) =
        favorite.accountId?.let { database.accountDao().getById(it) }
            ?: database.accountDao().findMatching(favorite.kind, favorite.serverUrl)

    private suspend fun writeApiFor(favorite: FavoriteEntity): ForgeApi {
        val account = accountForFavorite(favorite)
            ?: throw ForgeException(
                null,
                "Add an account for this server and enable editing with a write token first.",
            )
        val writeToken = accounts.writeTokenFor(account.id)
            ?: throw ForgeException(
                null,
                "Editing is not enabled for @${account.username}. Add a write token under Accounts first.",
            )
        return apiFactory.create(ForgeKind.fromName(favorite.kind), favorite.serverUrl, writeToken)
    }

    /** Fetches the latest file content and blob SHA from the forge for editing [branch]. */
    suspend fun getFileForEdit(favoriteId: Long, branch: String, path: String): EditableFile =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            writeApiFor(favorite).getFileForEdit(favorite.toRef(), branch, path)
        }

    /**
     * Commits an edit using the blob SHA the edit was based on. Forges reject a stale
     * SHA, so concurrent remote changes surface as conflicts instead of being overwritten.
     */
    suspend fun commitFileEdit(
        favoriteId: Long,
        branch: String,
        path: String,
        baseSha: String,
        text: String,
        message: String,
    ): Result<EditCommitResult> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedMessage = message.trim()
            require(trimmedMessage.isNotEmpty()) { "Enter a commit message." }
            require(trimmedMessage.length <= EditLimits.MAX_COMMIT_MESSAGE_CHARS) {
                "The commit message is too long."
            }
            require(text.toByteArray(Charsets.UTF_8).size <= EditLimits.MAX_EDIT_BYTES) {
                "Files larger than 512 KB cannot be committed from GiteaHub."
            }
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val result = writeApiFor(favorite).putFile(
                ref = favorite.toRef(),
                branch = branch,
                path = path,
                contentBase64 = encodeBase64Utf8(text),
                sha = baseSha,
                message = trimmedMessage,
            )
            draftDao.delete(favoriteId, branch, path)
            cacheDao.deleteDirectoriesForFavorite(favoriteId)
            cacheDao.deletePathDatesForFavorite(favoriteId)
            deleteFileCacheForFavorite(favoriteId)
            cacheDao.deleteCommitPagesForFavorite(favoriteId)
            cacheDao.deleteTreeForFavorite(favoriteId)
            // Cached commit details are immutable per SHA and stay valid for offline History.
            favoriteDao.update(
                favorite.copy(
                    lastCommitAt = System.currentTimeMillis(),
                    lastCommitSha = result.commitSha,
                    lastCommitTitle = trimmedMessage.lineSequence().first().trim(),
                    fetchedAt = 0,
                    lastError = null,
                ),
            )
            result
        }
    }

    suspend fun getDraft(favoriteId: Long, branch: String, path: String): EditDraft? =
        withContext(Dispatchers.IO) {
            draftDao.get(favoriteId, branch, path)?.let {
                EditDraft(it.favoriteId, it.branch, it.path, it.baseSha, it.text, it.updatedAt)
            }
        }

    suspend fun saveDraft(
        favoriteId: Long,
        branch: String,
        path: String,
        baseSha: String,
        text: String,
    ) = withContext(Dispatchers.IO) {
        draftDao.put(
            EditDraftEntity(
                favoriteId = favoriteId,
                branch = branch,
                path = path,
                baseSha = baseSha,
                text = text,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteDraft(favoriteId: Long, branch: String, path: String) =
        withContext(Dispatchers.IO) {
            draftDao.delete(favoriteId, branch, path)
        }

    /** Creates a new UTF-8 text file on [branch]. */
    suspend fun createTextFile(
        favoriteId: Long,
        branch: String,
        path: String,
        text: String,
        message: String,
    ): Result<EditCommitResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanPath = validateNewPath(path)
            val messageTrim = validateCommitMessage(message)
            require(text.toByteArray(Charsets.UTF_8).size <= EditLimits.MAX_EDIT_BYTES) {
                "Files larger than 512 KB cannot be created from GiteaHub."
            }
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val result = writeApiFor(favorite).createFile(
                ref = favorite.toRef(),
                branch = branch,
                path = cleanPath,
                contentBase64 = encodeBase64Utf8(text),
                message = messageTrim,
            )
            afterFileWrite(favorite, branch, cleanPath, messageTrim, result)
            result
        }
    }

    /** Uploads a binary file (for example an image) by creating it through the contents API. */
    suspend fun createBinaryFile(
        favoriteId: Long,
        branch: String,
        path: String,
        bytes: ByteArray,
        message: String,
    ): Result<EditCommitResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanPath = validateNewPath(path)
            val messageTrim = validateCommitMessage(message)
            require(bytes.isNotEmpty()) { "The selected file is empty." }
            require(bytes.size <= AuthoringLimits.MAX_UPLOAD_BYTES) {
                "Uploads are limited to ${AuthoringLimits.MAX_UPLOAD_BYTES / (1024 * 1024)} MB."
            }
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val encoded = java.util.Base64.getEncoder().encodeToString(bytes)
            val result = writeApiFor(favorite).createFile(
                ref = favorite.toRef(),
                branch = branch,
                path = cleanPath,
                contentBase64 = encoded,
                message = messageTrim,
            )
            afterFileWrite(favorite, branch, cleanPath, messageTrim, result)
            result
        }
    }

    /**
     * Deletes a file with a commit. When [refName] is a tag the delete is applied to the
     * favorite's default branch instead (tags cannot be committed to).
     */
    suspend fun deleteFile(
        favoriteId: Long,
        refName: String,
        path: String,
        message: String,
    ): Result<EditCommitResult> = withContext(Dispatchers.IO) {
        runCatching {
            val messageTrim = validateCommitMessage(message)
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val tags = knownTags[favoriteId] ?: runCatching {
                listRefs(favoriteId).tags.map { it.name }.toSet()
            }.getOrNull()?.also { knownTags[favoriteId] = it }
            val branch = if (tags?.contains(refName) == true) favorite.defaultBranch else {
                refName.ifBlank { favorite.defaultBranch }
            }
            val api = writeApiFor(favorite)
            val meta = api.getFileMetadata(favorite.toRef(), branch, path)
            if (!meta.isFile) throw ForgeException(null, "Only files can be deleted.")
            val result = api.deleteFile(favorite.toRef(), branch, path, meta.sha, messageTrim)
            afterFileWrite(favorite, branch, path, messageTrim, result)
            result
        }
    }

    /**
     * Safe authoring workflow: creates [newBranchName] from [baseBranch], commits the edit
     * there, then opens a pull request into [baseBranch]. If the commit fails the freshly
     * created branch is removed; the original branch is never modified directly.
     */
    suspend fun commitEditViaPullRequest(
        favoriteId: Long,
        baseBranch: String,
        newBranchName: String,
        path: String,
        baseSha: String,
        text: String,
        message: String,
        prTitle: String,
    ): Result<EditCommitResult> = withContext(Dispatchers.IO) {
        runCatching {
            val messageTrim = validateCommitMessage(message)
            require(text.toByteArray(Charsets.UTF_8).size <= EditLimits.MAX_EDIT_BYTES) {
                "Files larger than 512 KB cannot be committed from GiteaHub."
            }
            val newBranch = newBranchName.trim()
            validateBranchName(newBranch)
            require(newBranch != baseBranch) { "Choose a new branch name different from '$baseBranch'." }
            val title = prTitle.trim().ifBlank { messageTrim.lineSequence().first().trim() }
                .take(AuthoringLimits.MAX_PR_TITLE_CHARS)
            require(title.isNotBlank()) { "Enter a pull request title or a commit message." }
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val api = writeApiFor(favorite)
            val ref = favorite.toRef()
            api.createBranch(ref, newBranch, baseBranch)
            val result = try {
                api.putFile(
                    ref = ref,
                    branch = newBranch,
                    path = path,
                    contentBase64 = encodeBase64Utf8(text),
                    sha = baseSha,
                    message = messageTrim,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Roll back only the branch we just created; the base branch was never touched.
                runCatching { api.deleteBranch(ref, newBranch) }
                throw e
            }
            clearCachesAfterWrite(favoriteId, newBranch, path)
            draftDao.delete(favoriteId, baseBranch, path)
            val prResult = runCatching {
                api.createPullRequest(
                    ref = ref,
                    title = title,
                    head = newBranch,
                    base = baseBranch,
                    body = messageTrim.take(AuthoringLimits.MAX_PR_BODY_CHARS),
                )
            }
            val pr = prResult.getOrNull()
            result.copy(
                prUrl = pr?.url?.takeIf { it.isNotBlank() },
                prError = prResult.exceptionOrNull()?.let { friendlyMessage(it) },
            )
        }
    }

    /** Creates a branch starting at [fromBranchCHO] (defaults to the favorite's default branch). */
    suspend fun createBranch(
        favoriteId: Long,
        branchName: String,
        fromBranch: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val name = branchName.trim()
            validateBranchName(name)
            require(name != fromBranch) { "The new branch needs a different name from '$fromBranch'." }
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            writeApiFor(favorite).createBranch(favorite.toRef(), name, fromBranch)
        }
    }

    /** Deletes a branch. The forge rejects deleting protected or default branches. */
    suspend fun deleteBranch(favoriteId: Long, branchName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(branchName.isNotBlank()) { "Choose a branch to delete." }
                val favorite = favoriteDao.getById(favoriteId)
                    ?: throw ForgeException(null, "This favorite no longer exists.")
                writeApiFor(favorite).deleteBranch(favorite.toRef(), branchName)
            }
        }

    private suspend fun afterFileWrite(
        favorite: FavoriteEntity,
        branch: String,
        path: String,
        message: String,
        result: EditCommitResult,
    ) {
        clearCachesAfterWrite(favorite.id, branch, path)
        if (branch == favorite.defaultBranch) {
            favoriteDao.update(
                favorite.copy(
                    lastCommitAt = System.currentTimeMillis(),
                    lastCommitSha = result.commitSha,
                    lastCommitTitle = message.lineSequence().first().trim(),
                    fetchedAt = 0,
                    lastError = null,
                ),
            )
        }
    }

    private suspend fun clearCachesAfterWrite(favoriteId: Long, branch: String, path: String) {
        draftDao.delete(favoriteId, branch, path)
        cacheDao.deleteDirectoriesForFavorite(favoriteId)
        cacheDao.deletePathDatesForFavorite(favoriteId)
        deleteFileCacheForFavorite(favoriteId)
        cacheDao.deleteCommitPagesForFavorite(favoriteId)
        cacheDao.deleteTreeForFavorite(favoriteId)
        // Cached commit details are immutable per SHA and stay valid for offline History.
    }

    private fun validateNewPath(path: String): String {
        val trimmed = path.trim()
        require(trimmed.isNotEmpty()) { "Enter a file path." }
        require(!trimmed.startsWith("/") && !trimmed.endsWith("/")) {
            "The path must be relative to the repository root without a leading or trailing slash."
        }
        require(!trimmed.contains('\\') && !trimmed.contains("//")) {
            "The path contains invalid characters."
        }
        val segments = trimmed.split('/')
        require(segments.none { it.isBlank() || it == "." || it == ".." }) {
            "The path must not contain empty, '.' or '..' segments."
        }
        return trimmed
    }

    private fun validateCommitMessage(message: String): String {
        val trimmed = message.trim()
        require(trimmed.isNotEmpty()) { "Enter a commit message." }
        require(trimmed.length <= EditLimits.MAX_COMMIT_MESSAGE_CHARS) { "The commit message is too long." }
        return trimmed
    }

    private fun validateBranchName(name: String) {
        require(name.isNotBlank()) { "Enter a branch name." }
        require(name.length <= 200) { "The branch name is too long." }
        require(!name.startsWith("/") && !name.endsWith("/") && !name.contains("..") && !name.contains(' ') &&
            !name.contains("~") && !name.contains("^") && !name.contains(":") && !name.endsWith(".lock")
        ) { "The branch name contains characters that are not allowed." }
    }

    // ---------------------------------------------------------------------
    // Repository discovery, management, issues, pull requests and releases
    // ---------------------------------------------------------------------

    private suspend fun apiForAccount(accountId: Long): ForgeApi {
        val entity = accounts.entity(accountId) ?: throw ForgeException(null, "The selected account no longer exists.")
        val token = accounts.tokenFor(accountId)
            ?: throw ForgeException(null, "This account has no read token. Enter one under Accounts first.")
        return apiFactory.create(ForgeKind.fromName(entity.kind), entity.serverUrl, token)
    }

    private suspend fun accountEntity(accountId: Long) =
        accounts.entity(accountId) ?: throw ForgeException(null, "The selected account no longer exists.")

    suspend fun accountRepos(accountId: Long, source: RepoListSource): Result<List<RepoCandidate>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val api = apiForAccount(accountId)
                when (source) {
                    RepoListSource.MY -> api.listAccountRepos()
                    RepoListSource.STARRED -> api.listStarred()
                    RepoListSource.WATCHED -> api.listWatchedRepos()
                    RepoListSource.MOST_VISITED -> emptyList()
                }
            }
        }

    suspend fun setStar(accountId: Long, owner: String, repo: String, starred: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val entity = accountEntity(accountId)
                apiForAccount(accountId).setStar(
                    RepoRef(ForgeKind.fromName(entity.kind), entity.serverUrl, owner, repo), starred,
                )
            }
        }

    suspend fun setWatch(accountId: Long, owner: String, repo: String, watching: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val entity = accountEntity(accountId)
                apiForAccount(accountId).setWatch(
                    RepoRef(ForgeKind.fromName(entity.kind), entity.serverUrl, owner, repo), watching,
                )
            }
        }

    suspend fun isStarred(accountId: Long, owner: String, repo: String): Boolean? =
        withContext(Dispatchers.IO) {
            runCatching {
                val entity = accountEntity(accountId)
                apiForAccount(accountId).isStarred(
                    RepoRef(ForgeKind.fromName(entity.kind), entity.serverUrl, owner, repo),
                )
            }.getOrNull()
        }

    suspend fun isWatching(accountId: Long, owner: String, repo: String): Boolean? =
        withContext(Dispatchers.IO) {
            runCatching {
                val entity = accountEntity(accountId)
                apiForAccount(accountId).isWatching(
                    RepoRef(ForgeKind.fromName(entity.kind), entity.serverUrl, owner, repo),
                )
            }.getOrNull()
        }

    suspend fun forkRepository(accountId: Long, owner: String, repo: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val entity = accountEntity(accountId)
                val forked = apiForAccount(accountId).forkRepository(
                    RepoRef(ForgeKind.fromName(entity.kind), entity.serverUrl, owner, repo),
                )
                "${forked.owner}/${forked.repo}"
            }
        }

    suspend fun createRepository(
        accountId: Long, owner: String?, name: String, description: String, private: Boolean,
    ): Result<RepoCandidate> = withContext(Dispatchers.IO) {
        runCatching {
            val entity = accountEntity(accountId)
            val kind = ForgeKind.fromName(entity.kind)
            apiForAccount(accountId).createRepository(
                owner?.trim()?.takeIf { it.isNotEmpty() }?.takeIf { !it.equals(entity.username, true) },
                name.trim(), description.trim(), private,
            ).copy(owner = owner?.trim()?.takeIf { it.isNotEmpty() } ?: entity.username, htmlUrl = "")
                .let { repo ->
                    val ownerName = owner?.trim()?.takeIf { it.isNotEmpty() } ?: entity.username
                    repo.copy(
                        owner = ownerName,
                        htmlUrl = if (kind == ForgeKind.GITHUB) "https://github.com/$ownerName/${repo.repo}"
                        else "${entity.serverUrl.trimEnd('/')}/$ownerName/${repo.repo}",
                    )
                }
        }
    }

    suspend fun listUnadoptedRepos(accountId: Long): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching { apiForAccount(accountId).listUnadoptedRepos() }
    }

    suspend fun adoptRepository(accountId: Long, fullName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val parts = fullName.trim().split('/')
            require(parts.size == 2 && parts.all { it.isNotBlank() }) { "The unadopted entry must look like owner/repo." }
            apiForAccount(accountId).adoptRepository(parts[0], parts[1])
        }
    }

    suspend fun searchRepositories(accountId: Long, query: String): Result<List<RepoCandidate>> =
        withContext(Dispatchers.IO) { runCatching { apiForAccount(accountId).searchRepositories(query.trim()) } }

    suspend fun searchIssues(accountId: Long, query: String): Result<List<IssueSummary>> =
        withContext(Dispatchers.IO) { runCatching { apiForAccount(accountId).searchIssues(query.trim()) } }

    suspend fun searchUsers(accountId: Long, query: String, organizations: Boolean): Result<List<UserSummary>> =
        withContext(Dispatchers.IO) { runCatching { apiForAccount(accountId).searchUsers(query.trim(), organizations) } }

    /** Adds a repo found in Explore/browse to local favorites; uses the account when supplied. */
    override suspend fun addFavoriteFromRepo(repo: RepoCandidate, accountId: Long?): Result<Favorite> =
        addFavorite(repo.htmlUrl, accountId)

    private suspend fun apiForFavorite(favoriteId: Long): ForgeApi {
        val favorite = favoriteDao.getById(favoriteId) ?: throw ForgeException(null, "This favorite no longer exists.")
        return apiFor(favorite)
    }

    private suspend fun writeApiForFavorite(favoriteId: Long): Pair<FavoriteEntity, ForgeApi> {
        val favorite = favoriteDao.getById(favoriteId) ?: throw ForgeException(null, "This favorite no longer exists.")
        return favorite to writeApiFor(favorite)
    }

    suspend fun getRepositoryDetails(favoriteId: Long): RepositoryDetails =
        withContext(Dispatchers.IO) { apiForFavorite(favoriteId).getRepositoryDetails(favoriteDao.getById(favoriteId)!!.toRef()) }

    suspend fun getLanguages(favoriteId: Long): Map<String, Long> =
        withContext(Dispatchers.IO) { apiForFavorite(favoriteId).getLanguages(favoriteDao.getById(favoriteId)!!.toRef()) }

    suspend fun getSocialList(favoriteId: Long, kind: SocialKind): List<SocialEntry> =
        withContext(Dispatchers.IO) { apiForFavorite(favoriteId).getSocialList(favoriteDao.getById(favoriteId)!!.toRef(), kind) }

    suspend fun listReleases(favoriteId: Long, page: Int = 1): List<ReleaseInfo> =
        withContext(Dispatchers.IO) { apiForFavorite(favoriteId).listReleases(favoriteDao.getById(favoriteId)!!.toRef(), page) }

    suspend fun updateRepositoryAndTopics(
        favoriteId: Long, name: String, description: String, private: Boolean,
        archived: Boolean, hasIssues: Boolean, hasWiki: Boolean, hasPullRequests: Boolean,
        defaultBranch: String, topics: List<String>,
    ): Result<RepositoryDetails> = withContext(Dispatchers.IO) {
        runCatching {
            val (favorite, api) = writeApiForFavorite(favoriteId)
            val oldRef = favorite.toRef()
            require(name.trim().isNotEmpty()) { "Repository name cannot be empty." }
            require(defaultBranch.trim().isNotEmpty()) { "Default branch cannot be empty." }
            val updated = api.updateRepository(
                oldRef, name.trim(), description.trim(), private, archived, hasIssues, hasWiki, hasPullRequests, defaultBranch.trim(),
            )
            val newRef = RepoRef(
                kind = ForgeKind.fromName(favorite.kind),
                serverUrl = favorite.serverUrl,
                owner = updated.owner.ifBlank { favorite.owner },
                repo = updated.repo.ifBlank { favorite.repo },
            )
            val newTopics = runCatching { api.updateTopics(newRef, topics.map { it.trim() }.filter { it.isNotEmpty() }.distinct()) }
                .getOrDefault(topics)
            val entity = favorite.copy(
                owner = newRef.owner, repo = newRef.repo,
                repoKey = repoKey(newRef.kind, newRef.serverUrl, newRef.owner, newRef.repo),
                description = updated.description, defaultBranch = updated.defaultBranch,
                htmlUrl = updated.htmlUrl, updatedAt = updated.updatedAt, sizeKb = updated.sizeKb,
                stars = updated.stars, forks = updated.forks, fetchedAt = 0, lastError = null,
            )
            favoriteDao.update(entity)
            cacheDao.deleteDirectoriesForFavorite(favoriteId)
            deleteFileCacheForFavorite(favoriteId)
            cacheDao.deleteTreeForFavorite(favoriteId)
            updated.copy(topics = newTopics)
        }
    }

    suspend fun transferRepository(favoriteId: Long, newOwner: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(newOwner.trim().isNotEmpty()) { "Enter the new owner's username." }
            val (favorite, api) = writeApiForFavorite(favoriteId)
            api.transferRepository(favorite.toRef(), newOwner.trim())
        }
    }

    suspend fun deleteRepository(favoriteId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (favorite, api) = writeApiForFavorite(favoriteId)
            api.deleteRepository(favorite.toRef())
            removeFavorite(favoriteId)
        }
    }

    suspend fun listCollaborators(favoriteId: Long): List<UserSummary> =
        withContext(Dispatchers.IO) { apiForFavorite(favoriteId).listCollaborators(favoriteDao.getById(favoriteId)!!.toRef()) }

    suspend fun addCollaborator(favoriteId: Long, username: String, permission: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(username.trim().isNotEmpty()) { "Enter a username." }
                val (favorite, api) = writeApiForFavorite(favoriteId)
                api.addCollaborator(favorite.toRef(), username.trim(), permission)
            }
        }

    suspend fun removeCollaborator(favoriteId: Long, username: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (favorite, api) = writeApiForFavorite(favoriteId)
                api.removeCollaborator(favorite.toRef(), username)
            }
        }

    override suspend fun listIssues(favoriteId: Long, state: String, page: Int): List<IssueSummary> =
        withContext(Dispatchers.IO) { apiForFavorite(favoriteId).listIssues(favoriteDao.getById(favoriteId)!!.toRef(), state, page) }

    override suspend fun getIssue(favoriteId: Long, number: Long): IssueDetail =
        withContext(Dispatchers.IO) { apiForFavorite(favoriteId).getIssue(favoriteDao.getById(favoriteId)!!.toRef(), number) }

    override suspend fun listIssueComments(favoriteId: Long, number: Long, page: Int): List<IssueComment> =
        withContext(Dispatchers.IO) { apiForFavorite(favoriteId).listIssueComments(favoriteDao.getById(favoriteId)!!.toRef(), number, page) }

    suspend fun listPullRequests(favoriteId: Long, state: String, page: Int = 1): List<PullRequestSummary> =
        withContext(Dispatchers.IO) { apiForFavorite(favoriteId).listPullRequests(favoriteDao.getById(favoriteId)!!.toRef(), state, page) }

    suspend fun getPullRequest(favoriteId: Long, number: Long): PullRequestDetail =
        withContext(Dispatchers.IO) {
            val ref = favoriteDao.getById(favoriteId)!!.toRef()
            apiForFavorite(favoriteId).getPullRequest(ref, number)
        }

    suspend fun getPullRequestDiff(favoriteId: Long, number: Long): List<CommitFile> =
        withContext(Dispatchers.IO) {
            val ref = favoriteDao.getById(favoriteId)!!.toRef()
            apiForFavorite(favoriteId).getPullRequestDiff(ref, number)
        }

    suspend fun listPullRequestCommits(favoriteId: Long, number: Long): List<CommitInfo> =
        withContext(Dispatchers.IO) { apiForFavorite(favoriteId).listPullRequestCommits(favoriteDao.getById(favoriteId)!!.toRef(), number) }

    // ---------------------------------------------------------------------
    // Interactive issues and pull requests (write token required)
    // ---------------------------------------------------------------------

    override suspend fun addIssueComment(favoriteId: Long, number: Long, body: String): Result<IssueComment> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(body.isNotBlank()) { "Comment cannot be empty." }
                val (favorite, api) = writeApiForFavorite(favoriteId)
                api.addIssueComment(favorite.toRef(), number, body.trim())
            }
        }

    override suspend fun createIssue(favoriteId: Long, title: String, body: String): Result<IssueSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(title.isNotBlank()) { "Issue title cannot be empty." }
                val (favorite, api) = writeApiForFavorite(favoriteId)
                api.createIssue(favorite.toRef(), title.trim(), body.trim())
            }
        }

    override suspend fun setIssueState(favoriteId: Long, number: Long, state: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(state == "open" || state == "closed") { "Unsupported issue state." }
                val (favorite, api) = writeApiForFavorite(favoriteId)
                api.setIssueState(favorite.toRef(), number, state)
            }
        }

    suspend fun setPullRequestState(favoriteId: Long, number: Long, state: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(state == "open" || state == "closed") { "Unsupported pull request state." }
                val (favorite, api) = writeApiForFavorite(favoriteId)
                api.setPullRequestState(favorite.toRef(), number, state)
            }
        }

    suspend fun mergePullRequest(
        favoriteId: Long,
        number: Long,
        method: String,
        message: String?,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(method in setOf("merge", "squash", "rebase")) { "Unsupported merge method." }
            val (favorite, api) = writeApiForFavorite(favoriteId)
            api.mergePullRequest(favorite.toRef(), number, method, message?.trim()?.takeIf { it.isNotEmpty() })
        }
    }

    suspend fun getCommitStatus(favoriteId: Long, sha: String): CommitStatus? =
        withContext(Dispatchers.IO) {
            runCatching {
                val ref = favoriteDao.getById(favoriteId)!!.toRef()
                apiForFavorite(favoriteId).getCommitStatus(ref, sha)
            }.getOrNull()
        }

    // ---------------------------------------------------------------------
    // Notifications, profiles and release asset streaming
    // ---------------------------------------------------------------------

    override suspend fun listNotifications(accountId: Long): Result<List<NotificationItem>> =
        withContext(Dispatchers.IO) { runCatching { apiForAccount(accountId).listNotifications() } }

    override suspend fun markNotificationRead(accountId: Long, threadId: String): Result<Unit> =
        withContext(Dispatchers.IO) { runCatching { apiForAccount(accountId).markNotificationRead(threadId) } }

    override suspend fun markAllNotificationsRead(accountId: Long): Result<Unit> =
        withContext(Dispatchers.IO) { runCatching { apiForAccount(accountId).markAllNotificationsRead() } }

    override suspend fun getUserProfile(accountId: Long, login: String): Result<UserProfile> =
        withContext(Dispatchers.IO) { runCatching { apiForAccount(accountId).getUserProfile(login) } }

    override suspend fun getUserRepositories(accountId: Long, login: String, page: Int): Result<List<RepoCandidate>> =
        withContext(Dispatchers.IO) { runCatching { apiForAccount(accountId).getUserRepositories(login, page) } }

    suspend fun listWikiPages(favoriteId: Long): List<WikiPageInfo> =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            apiFor(favorite).listWikiPages(favorite.toRef())
        }

    suspend fun getWikiPage(favoriteId: Long, pageName: String): WikiPage =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            apiFor(favorite).getWikiPage(favorite.toRef(), pageName)
        }

    suspend fun streamReleaseAsset(favoriteId: Long, asset: ReleaseAsset, sink: (InputStream) -> Unit) =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            apiFor(favorite).streamReleaseAsset(favorite.toRef(), asset, sink)
        }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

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
        const val COMMIT_TTL_MS = 10 * 60 * 1000L
        const val TREE_TTL_MS = 10 * 60 * 1000L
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
    field: RepoSortField = RepoSortField.LAST_MODIFIED,
    direction: SortDirection = SortDirection.DESCENDING,
): List<Favorite> {
    val order = if (direction == SortDirection.DESCENDING) -1 else 1
    return favorites.sortedWith { a, b ->
        val primary = when (field) {
            RepoSortField.NAME -> order * compareFavoriteNames(a, b)
            RepoSortField.SIZE -> order * a.sizeKb.compareTo(b.sizeKb)
            RepoSortField.LAST_MODIFIED -> order * a.sortTimestamp.compareTo(b.sortTimestamp)
            RepoSortField.STARS -> order * a.stars.compareTo(b.stars)
            RepoSortField.FORKS -> order * a.forks.compareTo(b.forks)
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
    stars = stars,
    forks = forks,
)
