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

    suspend fun tokenFor(id: Long): String? = withContext(Dispatchers.IO) {
        accountDao.getById(id)?.let { entity ->
            runCatching { CredentialCipher.decrypt(entity.encryptedToken) }.getOrNull()
        }
    }

    suspend fun add(kind: ForgeKind, rawServerUrl: String, rawToken: String): Result<Account> =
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
                val encrypted = CredentialCipher.encrypt(token)
                val entity = AccountEntity(
                    kind = kind.name,
                    serverUrl = serverUrl,
                    username = username,
                    encryptedToken = encrypted,
                )
                val id = accountDao.insert(entity)
                entity.copy(id = id).toAccount()
            }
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
)
