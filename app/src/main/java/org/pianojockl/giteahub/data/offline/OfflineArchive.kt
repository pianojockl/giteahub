package org.pianojockl.giteahub.data.offline

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipFile

class ArchiveException(message: String) : IOException(message)

data class ExtractionStats(val bytes: Long, val files: Int)

/**
 * Safe extraction of forge zip archives. The download size, extracted size and file
 * count are capped, and every entry is checked to stay inside the target directory.
 */
object OfflineArchive {
    const val MAX_DOWNLOAD_BYTES = 200L * 1024 * 1024
    const val MAX_EXTRACTED_BYTES = 350L * 1024 * 1024
    const val MAX_SINGLE_FILE_BYTES = 100L * 1024 * 1024
    const val MAX_FILES = 20_000

    fun copyLimited(input: InputStream, output: OutputStream, maxBytes: Long): Long {
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw ArchiveException(
                    "The archive is larger than ${maxBytes / (1024 * 1024)} MB and cannot be downloaded.",
                )
            }
            output.write(buffer, 0, read)
        }
        return total
    }

    fun extract(zipFile: File, targetDir: File): ExtractionStats {
        val root = targetDir.canonicalFile
        if (!root.exists() && !root.mkdirs()) throw ArchiveException("Could not create the snapshot directory.")
        var totalBytes = 0L
        var fileCount = 0

        ZipFile(zipFile).use { zip ->
            val parsed = mutableListOf<Pair<java.util.zip.ZipEntry, List<String>>>()
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory || entry.name.isBlank()) continue
                parsed += entry to safeSegments(entry.name)
            }
            val wrapper = commonWrapper(parsed.map { it.second })
            for ((entry, segments) in parsed) {
                val relative = if (wrapper != null) segments.drop(1) else segments
                if (relative.isEmpty()) continue
                fileCount += 1
                if (fileCount > MAX_FILES) {
                    throw ArchiveException("The archive contains more than $MAX_FILES files and cannot be extracted.")
                }
                val destination = File(root, relative.joinToString("/")).canonicalFile
                if (destination == root || !destination.path.startsWith(root.path + File.separator)) {
                    throw ArchiveException("The archive contains an unsafe path: ${entry.name}")
                }
                destination.parentFile?.mkdirs()
                var fileBytes = 0L
                zip.getInputStream(entry).use { input ->
                    destination.outputStream().buffered().use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            fileBytes += read
                            totalBytes += read
                            if (fileBytes > MAX_SINGLE_FILE_BYTES) {
                                throw ArchiveException("A file in the archive is too large to extract safely.")
                            }
                            if (totalBytes > MAX_EXTRACTED_BYTES) {
                                throw ArchiveException(
                                    "The extracted archive would exceed ${MAX_EXTRACTED_BYTES / (1024 * 1024)} MB.",
                                )
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (entry.time > 0) destination.setLastModified(entry.time)
            }
        }
        return ExtractionStats(totalBytes, fileCount)
    }

    private fun safeSegments(name: String): List<String> {
        if (name.startsWith("/") || name.startsWith("\\") || name.contains('\\') || name.contains('\u0000')) {
            throw ArchiveException("The archive contains an unsafe path: $name")
        }
        val segments = name.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.isEmpty() || segments.any { it == ".." }) {
            throw ArchiveException("The archive contains an unsafe path: $name")
        }
        return segments
    }

    /**
     * GitHub zipballs and Gitea archives wrap the repository in one top-level
     * directory. Strip it when every entry shares the same first segment.
     */
    private fun commonWrapper(paths: List<List<String>>): String? {
        if (paths.isEmpty()) return null
        val first = paths.first().firstOrNull() ?: return null
        if (paths.any { it.firstOrNull() != first }) return null
        if (paths.none { it.size > 1 }) return null
        return first
    }
}
