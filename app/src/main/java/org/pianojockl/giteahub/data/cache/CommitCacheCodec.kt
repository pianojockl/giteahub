package org.pianojockl.giteahub.data.cache

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.pianojockl.giteahub.data.forge.forgeJson
import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitFile
import org.pianojockl.giteahub.data.model.CommitInfo

/** JSON codecs for cached commit history pages and cached commit diffs. */
object CommitCacheCodec {

    fun encodeCommits(commits: List<CommitInfo>): String = buildJsonArray {
        commits.forEach { commit ->
            addJsonObject {
                put("sha", commit.sha)
                put("title", commit.title)
                put("authorName", commit.authorName)
                put("date", commit.date)
                put("htmlUrl", commit.htmlUrl)
            }
        }
    }.toString()

    fun decodeCommits(json: String): List<CommitInfo>? = runCatching {
        val array = forgeJson.parseToJsonElement(json) as? JsonArray ?: return null
        array.map { element ->
            val obj = element as? JsonObject ?: error("Invalid commit entry")
            CommitInfo(
                sha = obj.str("sha") ?: error("Missing commit sha"),
                title = obj.str("title").orEmpty(),
                authorName = obj.str("authorName").orEmpty(),
                date = obj.long("date") ?: 0L,
                htmlUrl = obj.str("htmlUrl").orEmpty(),
            )
        }
    }.getOrNull()

    fun encodeCommitDetail(detail: CommitDetail): String = buildJsonObject {
        put("sha", detail.sha)
        put("title", detail.title)
        put("message", detail.message)
        put("authorName", detail.authorName)
        put("date", detail.date)
        put("htmlUrl", detail.htmlUrl)
        put(
            "files",
            buildJsonArray {
                detail.files.forEach { file ->
                    addJsonObject {
                        put("filename", file.filename)
                        file.previousFilename?.let { put("previousFilename", it) }
                        put("status", file.status)
                        put("additions", file.additions)
                        put("deletions", file.deletions)
                        put("changes", file.changes)
                        file.patch?.let { put("patch", it) }
                        if (file.binary) put("binary", true)
                    }
                }
            },
        )
    }.toString()

    fun decodeCommitDetail(json: String): CommitDetail? = runCatching {
        val obj = forgeJson.parseToJsonElement(json) as? JsonObject ?: return null
        val files = (obj["files"] as? JsonArray)?.mapNotNull { element ->
            val file = element as? JsonObject ?: return@mapNotNull null
            val filename = file.str("filename") ?: return@mapNotNull null
            CommitFile(
                filename = filename,
                previousFilename = file.str("previousFilename"),
                status = file.str("status") ?: "modified",
                additions = file.long("additions")?.toInt() ?: 0,
                deletions = file.long("deletions")?.toInt() ?: 0,
                changes = file.long("changes")?.toInt() ?: 0,
                patch = file.str("patch"),
                binary = file.bool("binary") ?: (file.str("patch") == null),
            )
        }.orEmpty()
        CommitDetail(
            sha = obj.str("sha") ?: return null,
            title = obj.str("title").orEmpty(),
            message = obj.str("message").orEmpty(),
            authorName = obj.str("authorName").orEmpty(),
            date = obj.long("date") ?: 0L,
            htmlUrl = obj.str("htmlUrl").orEmpty(),
            files = files,
        )
    }.getOrNull()
}

private fun JsonObject.str(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull

private fun JsonObject.bool(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull
