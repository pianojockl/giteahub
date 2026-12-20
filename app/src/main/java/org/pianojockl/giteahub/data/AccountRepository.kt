package org.pianojockl.giteahub.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.data.db.AccountDao
import org.pianojockl.giteahub.data.db.AccountEntity
import org.pianojockl.giteahub.data.db.FavoriteDao
import org.pianojockl.giteahub.data.forge.ForgeApiFactory
import org.pianojockl.giteahub.data.model.Account
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.ForgeUrls
import org.pianojockl.giteahub.data.settings.CredentialCipher
import java.net.URI

class AccountRepository(
    private val accountDao: AccountDao,
    private val favoriteDao: FavoriteDao,
    private val apiFactory: ForgeApiFactory,
) {
    val accounts: Flow<List<Account>> =
        accountDao.observeAll().map { list -> list.map { it.toAccount() } }

    suspend fun account(id: Long): Account? = withContext(Dispatchers.IO) {
        accountDao.getById(id)?.toAccount()
    }

    suspend fun entity(id: Long): AccountEntity? = withContext(Dispatchers.IO) {
        accountDao.getById(id)
    }

    suspend fun tokenFor(id: Long): String? = withContext(Dispatchers.IO) {
        accountDao.getById(id)?.let { entity ->
            if (entity.encryptedToken.isEmpty()) return@let null
            runCatching { CredentialCipher.decrypt(entity.encryptedToken) }.getOrNull()
        }
    }

    /** Sets or replaces the read token for an account (also used for backups restored without tokens). */
    suspend fun setReadToken(accountId: Long, rawToken: String): Result<Account> =
        withContext(Dispatchers.IO) {
            runCatching {
                val entity = accountDao.getById(accountId)
                    ?: throw IllegalArgumentException("The selected account no longer exists.")
                val token = rawToken.trim()
                require(token.isNotEmpty()) { "An access token is required." }
                val kind = ForgeKind.fromName(entity.kind)
                val username = apiFactory.create(kind, entity.serverUrl, token).currentUsername()
                require(username == entity.username) {
                    "The token belongs to @$username, not @${entity.username}."
                }
                val encrypted = CredentialCipher.encrypt(token)
                accountDao.updateReadToken(accountId, encrypted)
                entity.copy(encryptedToken = encrypted).toAccount()
            }
        }

    /**
     * Returns the opt-in write token for an account, or null if editing is not enabled.
     * The write token is stored separately from the read token and is never exposed to the UI.
     */
    suspend fun writeTokenFor(id: Long): String? = withContext(Dispatchers.IO) {
        accountDao.getById(id)?.encryptedWriteToken?.let { encrypted ->
            runCatching { CredentialCipher.decrypt(encrypted) }.getOrNull()
        }
    }

    suspend fun add(
        kind: ForgeKind,
        rawServerUrl: String,
        rawToken: String,
        rawWriteToken: String? = null,
    ): Result<Account> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = rawToken.trim()
                require(token.isNotEmpty()) { "An access token is required for an account." }
                val serverUrl = ForgeUrls.normalizeServerUrl(kind, rawServerUrl)
                if (kind == ForgeKind.GITEA) {
                    val uri = runCatching { URI(serverUrl) }.getOrNull()
                        ?: throw IllegalArgumentException(
                            "Enter a valid Gitea server URL, for example https://gitea.example.com.",
                        )
                    require(uri.host != null) { "Enter a valid Gitea server URL, for example https://gitea.example.com." }
                    require(uri.scheme == "https") { "The Gitea server URL must start with https://." }
                }
                val api = apiFactory.create(kind, serverUrl, token)
                val username = api.currentUsername()
                val writeToken = rawWriteToken?.trim()?.takeIf { it.isNotEmpty() }
                val encryptedWrite = writeToken?.let { validateWriteToken(kind, serverUrl, it, username) }
                val encrypted = CredentialCipher.encrypt(token)
                val entity = AccountEntity(
                    kind = kind.name,
                    serverUrl = serverUrl,
                    username = username,
                    encryptedToken = encrypted,
                    encryptedWriteToken = encryptedWrite,
                )
                val id = accountDao.insert(entity)
                entity.copy(id = id).toAccount()
            }
        }

    /** Enables editing with a write token, or disables it when [rawWriteToken] is null/blank. */
    suspend fun setWriteToken(accountId: Long, rawWriteToken: String?): Result<Account> =
        withContext(Dispatchers.IO) {
            runCatching {
                val entity = accountDao.getById(accountId)
                    ?: throw IllegalArgumentException("The selected account no longer exists.")
                val token = rawWriteToken?.trim()?.takeIf { it.isNotEmpty() }
                val encrypted = token?.let {
                    validateWriteToken(
                        ForgeKind.fromName(entity.kind),
                        entity.serverUrl,
                        it,
                        entity.username,
                    )
                }
                accountDao.updateWriteToken(accountId, encrypted)
                entity.copy(encryptedWriteToken = encrypted).toAccount()
            }
        }

    private suspend fun validateWriteToken(
        kind: ForgeKind,
        serverUrl: String,
        writeToken: String,
        expectedUsername: String,
    ): String {
        val writeUser = apiFactory.create(kind, serverUrl, writeToken).currentUsername()
        require(writeUser == expectedUsername) {
            "The write token belongs to @$writeUser, not @$expectedUsername. Use a write token for the same account."
        }
        return CredentialCipher.encrypt(writeToken)
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) {
        favoriteDao.unlinkAccount(id)
        accountDao.deleteById(id)
    }
}

private fun AccountEntity.toAccount(): Account = Account(
    id = id,
    kind = ForgeKind.fromName(kind),
    serverUrl = serverUrl,
    username = username,
    hasToken = encryptedToken.isNotEmpty(),
    canWrite = encryptedWriteToken != null,
)
