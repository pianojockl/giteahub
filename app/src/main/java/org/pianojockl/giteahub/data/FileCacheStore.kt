package org.pianojockl.giteahub.data

import java.io.File
import java.security.MessageDigest

/**
 * Stores cached file previews on the filesystem instead of in SQLite BLOBs.
 * SQLite's CursorWindow cannot load single rows larger than about 2 MB, which
 * made large README/Markdown files fail with "Row too big to fit into CursorWindow".
 */
class FileCacheStore(private val directory: File) {

    fun keyFor(favoriteId: Long, ref: String, path: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$favoriteId\u0000$ref\u0000$path".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun write(key: String, bytes: ByteArray): Boolean = runCatching {
        directory.mkdirs()
        val target = File(directory, key)
        val tmp = File(directory, "$key.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
        }
        true
    }.getOrDefault(false)

    fun read(key: String): ByteArray? = runCatching {
        val file = File(directory, key)
        if (file.isFile) file.readBytes() else null
    }.getOrNull()

    fun delete(key: String) {
        runCatching { File(directory, key).delete() }
    }

    fun clear() {
        runCatching { directory.listFiles()?.forEach { it.delete() } }
    }
}
