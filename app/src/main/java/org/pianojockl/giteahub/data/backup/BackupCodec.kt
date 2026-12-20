package org.pianojockl.giteahub.data.backup

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.pianojockl.giteahub.data.forge.forgeJson

data class BackupAccount(
    val kind: String,
    val serverUrl: String,
    val username: String,
)

data class BackupFavorite(
    val kind: String,
    val serverUrl: String,
    val owner: String,
    val repo: String,
    val repoKey: String,
    val accountKind: String?,
    val accountServerUrl: String?,
    val accountUsername: String?,
    val description: String,
    val defaultBranch: String,
    val htmlUrl: String,
    val updatedAt: Long?,
    val lastCommitAt: Long?,
    val lastCommitSha: String?,
    val lastCommitTitle: String?,
    val lastCommitAuthor: String?,
    val fetchedAt: Long,
    val lastError: String?,
    val addedAt: Long,
    val sizeKb: Long,
    val stars: Long,
    val forks: Long,
)

data class BackupDraft(
    val favoriteKey: String,
    val branch: String,
    val path: String,
    val baseSha: String,
    val text: String,
    val updatedAt: Long,
)

data class BackupData(
    val version: Int = 1,
    val settings: Map<String, String> = emptyMap(),
    val accounts: List<BackupAccount> = emptyList(),
    val favorites: List<BackupFavorite> = emptyList(),
    val drafts: List<BackupDraft> = emptyList(),
)

/** JSON serialization for GiteaHub backup files. Tokens and offline snapshots are never included. */
object BackupCodec {
    const val APP_ID = "giteahub"
    const val VERSION = 1

    fun encode(data: BackupData): String = buildJsonObject {
        put("app", APP_ID)
        put("version", VERSION)
        put(
            "settings",
            buildJsonObject { data.settings.forEach { (key, value) -> put(key, value) } },
        )
        put(
            "accounts",
            buildJsonArray {
                data.accounts.forEach { account ->
                    addJsonObject {
                        put("kind", account.kind)
                        put("serverUrl", account.serverUrl)
                        put("username", account.username)
                    }
                }
            },
        )
        put(
            "favorites",
            buildJsonArray {
                data.favorites.forEach { favorite ->
                    addJsonObject {
                        put("kind", favorite.kind)
                        put("serverUrl", favorite.serverUrl)
                        put("owner", favorite.owner)
                        put("repo", favorite.repo)
                        put("repoKey", favorite.repoKey)
                        favorite.accountKind?.let { put("accountKind", it) }
                        favorite.accountServerUrl?.let { put("accountServerUrl", it) }
                        favorite.accountUsername?.let { put("accountUsername", it) }
                        put("description", favorite.description)
                        put("defaultBranch", favorite.defaultBranch)
                        put("htmlUrl", favorite.htmlUrl)
                        favorite.updatedAt?.let { put("updatedAt", it) }
                        favorite.lastCommitAt?.let { put("lastCommitAt", it) }
                        favorite.lastCommitSha?.let { put("lastCommitSha", it) }
                        favorite.lastCommitTitle?.let { put("lastCommitTitle", it) }
                        favorite.lastCommitAuthor?.let { put("lastCommitAuthor", it) }
                        put("fetchedAt", favorite.fetchedAt)
                        favorite.lastError?.let { put("lastError", it) }
                        put("addedAt", favorite.addedAt)
                        put("sizeKb", favorite.sizeKb)
                        put("stars", favorite.stars)
                        put("forks", favorite.forks)
                    }
                }
            },
        )
        put(
            "drafts",
            buildJsonArray {
                data.drafts.forEach { draft ->
                    addJsonObject {
                        put("favoriteKey", draft.favoriteKey)
                        put("branch", draft.branch)
                        put("path", draft.path)
                        put("baseSha", draft.baseSha)
                        put("text", draft.text)
                        put("updatedAt", draft.updatedAt)
                    }
                }
            },
        )
    }.toString()

    fun decode(json: String): BackupData? = runCatching {
        val root = forgeJson.parseToJsonElement(json) as? JsonObject ?: return null
        if (root.str("app") != APP_ID) return null
        val version = root.long("version")?.toInt() ?: return null
        if (version != VERSION) return null
        val settings = (root["settings"] as? JsonObject)?.mapNotNull { (key, value) ->
            (value as? JsonPrimitive)?.contentOrNull?.let { key to it }
        }?.toMap().orEmpty()
        val accounts = (root["accounts"] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            BackupAccount(
                kind = obj.str("kind") ?: return@mapNotNull null,
                serverUrl = obj.str("serverUrl") ?: return@mapNotNull null,
                username = obj.str("username") ?: return@mapNotNull null,
            )
        }.orEmpty()
        val favorites = (root["favorites"] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            BackupFavorite(
                kind = obj.str("kind") ?: return@mapNotNull null,
                serverUrl = obj.str("serverUrl") ?: return@mapNotNull null,
                owner = obj.str("owner") ?: return@mapNotNull null,
                repo = obj.str("repo") ?: return@mapNotNull null,
                repoKey = obj.str("repoKey") ?: return@mapNotNull null,
                accountKind = obj.str("accountKind"),
                accountServerUrl = obj.str("accountServerUrl"),
                accountUsername = obj.str("accountUsername"),
                description = obj.str("description").orEmpty(),
                defaultBranch = obj.str("defaultBranch")?.takeIf { it.isNotBlank() } ?: "main",
                htmlUrl = obj.str("htmlUrl").orEmpty(),
                updatedAt = obj.long("updatedAt"),
                lastCommitAt = obj.long("lastCommitAt"),
                lastCommitSha = obj.str("lastCommitSha"),
                lastCommitTitle = obj.str("lastCommitTitle"),
                lastCommitAuthor = obj.str("lastCommitAuthor"),
                fetchedAt = obj.long("fetchedAt") ?: 0L,
                lastError = obj.str("lastError"),
                addedAt = obj.long("addedAt") ?: System.currentTimeMillis(),
                sizeKb = obj.long("sizeKb") ?: 0L,
                stars = obj.long("stars") ?: 0L,
                forks = obj.long("forks") ?: 0L,
            )
        }.orEmpty()
        val drafts = (root["drafts"] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            BackupDraft(
                favoriteKey = obj.str("favoriteKey") ?: return@mapNotNull null,
                branch = obj.str("branch") ?: return@mapNotNull null,
                path = obj.str("path") ?: return@mapNotNull null,
                baseSha = obj.str("baseSha") ?: return@mapNotNull null,
                text = obj.str("text") ?: return@mapNotNull null,
                updatedAt = obj.long("updatedAt") ?: 0L,
            )
        }.orEmpty()
        BackupData(version = version, settings = settings, accounts = accounts, favorites = favorites, drafts = drafts)
    }.getOrNull()
}

private fun JsonObject.str(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull
