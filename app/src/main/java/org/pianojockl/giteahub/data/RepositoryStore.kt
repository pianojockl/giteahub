package org.pianojockl.giteahub.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.data.db.FavoriteDao
import org.pianojockl.giteahub.data.db.FavoriteEntity
import org.pianojockl.giteahub.data.db.GiteaHubDatabase
import org.pianojockl.giteahub.data.forge.ForgeApi
import org.pianojockl.giteahub.data.forge.ForgeApiFactory
import org.pianojockl.giteahub.data.forge.ForgeException
import org.pianojockl.giteahub.data.forge.ForgeLimits
import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitInfo
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.RefInfo
import org.pianojockl.giteahub.data.model.RefKind
import org.pianojockl.giteahub.data.model.RefSet
import org.pianojockl.giteahub.data.model.RepoCandidate
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.RepoRef
import org.pianojockl.giteahub.data.settings.CredentialCipher
import java.util.Locale

data class EntryDatesResult(
    val dates: Map<String, Long>,
    val error: String?,
)

/** Local favorites and every read operation against the forges. */
class RepositoryStore(
    private val database: GiteaHubDatabase,
    private val accounts: AccountRepository,
    private val apiFactory: ForgeApiFactory,
) {
    private val favoriteDao: FavoriteDao = database.favoriteDao()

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
                )
                val id = favoriteDao.insert(entity)
                favoriteDao.getById(id)?.toFavorite()
                    ?: throw IllegalStateException("Could not save the favorite.")
            }
        }

    suspend fun removeFavorite(id: Long) = withContext(Dispatchers.IO) {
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
            val ref = RepoRef(
                kind = ForgeKind.fromName(favorite.kind),
                serverUrl = favorite.serverUrl,
                owner = favorite.owner,
                repo = favorite.repo,
            )
            val commit = api.getLatestCommit(ref, favorite.defaultBranch)
            val now = System.currentTimeMillis()
            val updated = if (commit != null) {
                favorite.copy(
                    lastCommitAt = commit.date,
                    lastCommitSha = commit.sha,
                    lastCommitTitle = commit.title,
                    lastCommitAuthor = commit.authorName,
                    fetchedAt = now,
                    lastError = null,
                )
            } else {
                favorite.copy(fetchedAt = now, lastError = null)
            }
            favoriteDao.update(updated)
            null
        } catch (e: Exception) {
            val message = friendlyMessage(e)
            favoriteDao.update(favorite.copy(lastError = message))
            message
        }
    }

    suspend fun listDirectory(favoriteId: Long, path: String, refName: String): List<RepoEntry> =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val api = apiFor(favorite)
            api.listDirectory(favorite.toRef(), refName, path)
        }

    suspend fun readFile(favoriteId: Long, path: String, refName: String) =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId)
                ?: throw ForgeException(null, "This favorite no longer exists.")
            val api = apiFor(favorite)
            api.getFileBytes(favorite.toRef(), refName, path)
        }

    /** Returns the root README, preferring Markdown-named files. */
    suspend fun findReadme(favoriteId: Long, refName: String): Pair<String, ByteArray>? =
        withContext(Dispatchers.IO) {
            val favorite = favoriteDao.getById(favoriteId) ?: return@withContext null
            val api = apiFor(favorite)
            val entries = api.listDirectory(favorite.toRef(), refName, "")
            val candidates = listOf("readme.md", "readme.markdown", "readme", "readme.txt", "readme.mdown")
            val match = candidates.firstNotNullOfOrNull { name ->
                entries.firstOrNull { !it.isDirectory && it.name.lowercase(Locale.ROOT) == name }
            } ?: return@withContext null
            val payload = api.getFileBytes(favorite.toRef(), refName, match.path)
            match.name to payload.bytes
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

    /** Fetches the last commit date touching each entry; failures leave that entry without a date. */
    suspend fun entryDates(
        favoriteId: Long,
        refName: String,
        entries: List<RepoEntry>,
    ): EntryDatesResult = withContext(Dispatchers.IO) {
        val favorite = favoriteDao.getById(favoriteId)
            ?: throw ForgeException(null, "This favorite no longer exists.")
        val api = apiFor(favorite)
        val ref = favorite.toRef()
        val semaphore = Semaphore(6)
        val results = coroutineScope {
            entries.map { entry ->
                async {
                    semaphore.withPermit {
                        runCatching { api.getPathLastModified(ref, refName, entry.path) }
                    }
                }
            }.awaitAll()
        }
        val dates = mutableMapOf<String, Long>()
        var firstError: Throwable? = null
        entries.forEachIndexed { index, entry ->
            val result = results[index]
            val date = result.getOrNull()
            if (date != null) dates[entry.path] = date
            if (result.isFailure && firstError == null) firstError = result.exceptionOrNull()
        }
        val error = firstError?.let { failure ->
            val message = friendlyMessage(failure)
            if (dates.isEmpty()) {
                message
            } else {
                "Some modification dates could not be loaded: $message"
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
        val accountId = favorite.accountId ?: return apiFactory.create(kind, favorite.serverUrl, null)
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

        fun repoKey(kind: ForgeKind, serverUrl: String, owner: String, repo: String): String =
            listOf(kind.name, serverUrl, owner, repo).joinToString("|") { it.lowercase(Locale.ROOT) }
    }
}

fun sortFavorites(favorites: List<Favorite>): List<Favorite> = favorites.sortedWith(
    compareByDescending<Favorite> { it.sortTimestamp }
        .thenBy { it.owner.lowercase(Locale.ROOT) }
        .thenBy { it.repo.lowercase(Locale.ROOT) }
        .thenBy { it.id },
)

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
)
