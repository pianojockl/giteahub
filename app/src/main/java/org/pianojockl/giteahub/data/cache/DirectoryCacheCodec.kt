package org.pianojockl.giteahub.data.cache

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.pianojockl.giteahub.data.forge.forgeJson
import org.pianojockl.giteahub.data.model.RepoEntry

/** Compact JSON encoding for cached directory listings. */
object DirectoryCacheCodec {

    fun encode(entries: List<RepoEntry>): String = buildJsonArray {
        entries.forEach { entry ->
            addJsonObject {
                put("name", entry.name)
                put("path", entry.path)
                put("directory", entry.isDirectory)
                entry.size?.let { put("size", it) }
                if (entry.isSubmodule) put("submodule", true)
            }
        }
    }.toString()

    fun decode(json: String): List<RepoEntry>? = runCatching {
        val array = forgeJson.parseToJsonElement(json) as? JsonArray ?: return null
        array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val path = obj["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            RepoEntry(
                name = name,
                path = path,
                isDirectory = obj["directory"]?.jsonPrimitive?.booleanOrNull ?: false,
                size = obj["size"]?.jsonPrimitive?.longOrNull,
                isSubmodule = obj["submodule"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }
    }.getOrNull()
}
