package org.pianojockl.giteahub.data.backup

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.data.db.AccountEntity
import org.pianojockl.giteahub.data.db.EditDraftEntity
import org.pianojockl.giteahub.data.db.FavoriteEntity
import org.pianojockl.giteahub.data.db.GiteaHubDatabase
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.ForgeUrls
import org.pianojockl.giteahub.data.settings.SettingsRepository
import java.util.Locale

/**
 * Exports and restores settings, favorites, accounts (metadata only, never tokens),
 * and local edit drafts as a JSON document via Android's Storage Access Framework.
 * Offline snapshots and cached files are not part of a backup.
 */
class BackupManager(
    context: Context,
    private val database: GiteaHubDatabase,
    private val settings: SettingsRepository,
) {
    private val appContext = context.applicationContext
    private val favoriteDao = database.favoriteDao()
    private val accountDao = database.accountDao()
    private val draftDao = database.draftDao()

    suspend fun exportTo(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val json = buildBackupJson()
            val output = appContext.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Could not open the destination file.")
            output.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        }
    }

    suspend fun restoreFrom(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val input = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open the backup file.")
            val json = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            restoreJson(json)
        }
    }

    internal suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        val accounts = accountDao.getAll()
        val accountById = accounts.associateBy { it.id }
        val favorites = favoriteDao.getAll()
        val drafts = draftDao.getAll()
        val data = BackupData(
            settings = settings.snapshot(),
            accounts = accounts.map { BackupAccount(it.kind, it.serverUrl, it.username) },
            favorites = favorites.map { favorite ->
                val account = favorite.accountId?.let { accountById[it] }
                BackupFavorite(
                    kind = favorite.kind,
                    serverUrl = favorite.serverUrl,
                    owner = favorite.owner,
                    repo = favorite.repo,
                    repoKey = favorite.repoKey,
                    accountKind = account?.kind,
                    accountServerUrl = account?.serverUrl,
                    accountUsername = account?.username,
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
            },
            drafts = drafts.mapNotNull { draft ->
                val favorite = favorites.firstOrNull { it.id == draft.favoriteId } ?: return@mapNotNull null
                BackupDraft(
                    favoriteKey = favorite.repoKey,
                    branch = draft.branch,
                    path = draft.path,
                    baseSha = draft.baseSha,
                    text = draft.text,
                    updatedAt = draft.updatedAt,
                )
            },
        )
        BackupCodec.encode(data)
    }

    internal suspend fun restoreJson(json: String): String = withContext(Dispatchers.IO) {
        val data = BackupCodec.decode(json)
            ?: throw IllegalArgumentException("This is not a valid GiteaHub backup file.")

        settings.restore(data.settings)

        val existingAccounts = accountDao.getAll()
        val accountIndex = mutableMapOf<String, Long>()
        existingAccounts.forEach { accountIndex[accountKey(it.kind, it.serverUrl, it.username)] = it.id }
        var accountsAdded = 0
        for (account in data.accounts) {
            if (account.kind != ForgeKind.GITHUB.name && account.kind != ForgeKind.GITEA.name) continue
            if (account.username.isBlank() || account.serverUrl.isBlank()) continue
            val kind = ForgeKind.fromName(account.kind)
            val serverUrl = ForgeUrls.normalizeServerUrl(kind, account.serverUrl)
            val key = accountKey(account.kind, serverUrl, account.username)
            if (key in accountIndex) continue
            val id = accountDao.insert(
                AccountEntity(
                    kind = kind.name,
                    serverUrl = serverUrl,
                    username = account.username,
                    // Tokens are never exported; restored accounts need a token entered in Accounts.
                    encryptedToken = "",
                    encryptedWriteToken = null,
                ),
            )
            accountIndex[key] = id
            accountsAdded += 1
        }

        val favoritesByKey = favoriteDao.getAll().associateBy { it.repoKey }.toMutableMap()
        var favoritesAdded = 0
        var favoritesKept = 0
        for (favorite in data.favorites) {
            if (favorite.kind != ForgeKind.GITHUB.name && favorite.kind != ForgeKind.GITEA.name) continue
            if (favorite.owner.isBlank() || favorite.repo.isBlank() || favorite.repoKey.isBlank()) continue
            if (favoritesByKey.containsKey(favorite.repoKey)) {
                favoritesKept += 1
                continue
            }
            val accountId = favorite.accountUsername?.let { username ->
                accountIndex[
                    accountKey(
                        favorite.accountKind ?: favorite.kind,
                        favorite.accountServerUrl ?: favorite.serverUrl,
                        username,
                    ),
                ]
            }
            val entity = FavoriteEntity(
                kind = favorite.kind,
                serverUrl = favorite.serverUrl,
                owner = favorite.owner,
                repo = favorite.repo,
                repoKey = favorite.repoKey,
                accountId = accountId,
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
            favoritesByKey[favorite.repoKey] = entity.copy(id = id)
            favoritesAdded += 1
        }

        var draftsRestored = 0
        for (draft in data.drafts) {
            val favorite = favoritesByKey[draft.favoriteKey] ?: continue
            if (draft.branch.isBlank() || draft.path.isBlank()) continue
            val existing = draftDao.get(favorite.id, draft.branch, draft.path)
            if (existing != null && existing.updatedAt >= draft.updatedAt) continue
            draftDao.put(
                EditDraftEntity(
                    favoriteId = favorite.id,
                    branch = draft.branch,
                    path = draft.path,
                    baseSha = draft.baseSha,
                    text = draft.text,
                    updatedAt = draft.updatedAt,
                ),
            )
            draftsRestored += 1
        }

        buildString {
            append("Backup restored: settings updated, ")
            append("$accountsAdded account(s) added, $favoritesAdded favorite(s) added")
            if (favoritesKept > 0) append(", $favoritesKept already present")
            append(", $draftsRestored draft(s) restored.")
            if (accountsAdded > 0) {
                append(" Tokens were not included; enter them in Accounts for restored accounts.")
            }
        }
    }

    private fun accountKey(kind: String, serverUrl: String, username: String): String =
        listOf(kind, serverUrl, username).joinToString("|") { it.lowercase(Locale.ROOT) }
}
