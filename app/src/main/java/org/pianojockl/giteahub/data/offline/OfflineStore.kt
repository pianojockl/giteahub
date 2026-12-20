package org.pianojockl.giteahub.data.offline

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.data.db.GiteaHubDatabase
import org.pianojockl.giteahub.data.db.OfflineSnapshotEntity
import org.pianojockl.giteahub.data.forge.ForgeLimits
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.OfflineSnapshot
import org.pianojockl.giteahub.data.model.OfflineStatus
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.TreeListing
import java.io.File
import java.io.IOException
import java.io.InputStream

const val ARG_OFFLINE_FAVORITE_ID = "favoriteId"
const val ARG_OFFLINE_REF = "ref"

sealed interface SnapshotFile {
    data class Found(val bytes: ByteArray, val size: Long) : SnapshotFile
    data class TooLarge(val size: Long) : SnapshotFile
    data object Missing : SnapshotFile
}

/** Owns offline snapshot metadata, app-private snapshot files and WorkManager scheduling. */
class OfflineStore(
    private val context: Context,
    database: GiteaHubDatabase,
) {
    private val dao = database.offlineDao()
    private val appContext = context.applicationContext

    val snapshots: Flow<List<OfflineSnapshot>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }

    suspend fun snapshot(favoriteId: Long): OfflineSnapshot? = withContext(Dispatchers.IO) {
        dao.get(favoriteId)?.toModel()
    }

    fun isNetworkAvailable(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun snapshotDir(favoriteId: Long): File =
        File(File(appContext.filesDir, "offline"), favoriteId.toString())

    fun workingDir(favoriteId: Long): File =
        File(File(appContext.filesDir, "offline-work"), favoriteId.toString())

    fun archiveFile(favoriteId: Long): File =
        File(File(appContext.cacheDir, "offline-downloads"), "$favoriteId.zip")

    fun workName(favoriteId: Long): String = "offline-sync-$favoriteId"

    suspend fun enqueueDownload(favorite: Favorite) = withContext(Dispatchers.IO) {
        markDownloadRequested(favorite)
        val request = OneTimeWorkRequestBuilder<OfflineSnapshotWorker>()
            .setInputData(
                workDataOf(
                    ARG_OFFLINE_FAVORITE_ID to favorite.id,
                    ARG_OFFLINE_REF to favorite.defaultBranch,
                ),
            )
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            workName(favorite.id),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    private suspend fun markDownloadRequested(favorite: Favorite) {
        val now = System.currentTimeMillis()
        val existing = dao.get(favorite.id)
        val row = if (existing != null && existing.status == OfflineStatus.READY &&
            existing.ref == favorite.defaultBranch && snapshotDir(favorite.id).isDirectory
        ) {
            existing.copy(downloading = true, error = null, updatedAt = now)
        } else {
            OfflineSnapshotEntity(
                favoriteId = favorite.id,
                ref = favorite.defaultBranch,
                status = OfflineStatus.PENDING,
                downloading = true,
                updatedAt = now,
            )
        }
        dao.upsert(row)
    }

    suspend fun cancelDownload(favoriteId: Long) = withContext(Dispatchers.IO) {
        WorkManager.getInstance(appContext).cancelUniqueWork(workName(favoriteId))
        // Clean up before updating the row that enables the download button again.
        cleanupWorkFiles(favoriteId)
        val existing = dao.get(favoriteId)
        val now = System.currentTimeMillis()
        if (existing != null && existing.status == OfflineStatus.READY && snapshotDir(favoriteId).isDirectory) {
            dao.upsert(existing.copy(downloading = false, error = null, updatedAt = now))
        } else {
            if (existing != null) dao.delete(favoriteId)
        }
    }

    suspend fun removeSnapshot(favoriteId: Long) = withContext(Dispatchers.IO) {
        WorkManager.getInstance(appContext).cancelUniqueWork(workName(favoriteId))
        // Remove files before deleting the row so a new download cannot start while cleanup runs.
        cleanupWorkFiles(favoriteId)
        deleteRecursively(snapshotDir(favoriteId))
        dao.delete(favoriteId)
    }

    fun cleanupWorkFiles(favoriteId: Long) {
        deleteRecursively(workingDir(favoriteId))
        archiveFile(favoriteId).delete()
    }

    /**
     * Atomically activates the extracted working directory and records the snapshot as
     * ready. The previous snapshot stays in place until the new one is fully extracted.
     */
    suspend fun finishSnapshot(
        favoriteId: Long,
        ref: String,
        commitSha: String?,
        commitAt: Long?,
        stats: ExtractionStats,
    ) = withContext(Dispatchers.IO) {
        val workDir = workingDir(favoriteId)
        if (!workDir.isDirectory) throw ArchiveException("The snapshot was not extracted correctly.")
        val finalDir = snapshotDir(favoriteId)
        finalDir.parentFile?.mkdirs()
        val backupDir = File(finalDir.parentFile, "$favoriteId.old")
        deleteRecursively(backupDir)
        if (finalDir.exists() && !finalDir.renameTo(backupDir)) {
            throw IOException("Could not move the previous offline snapshot aside.")
        }
        if (!workDir.renameTo(finalDir)) {
            if (backupDir.exists()) backupDir.renameTo(finalDir)
            throw IOException("Could not activate the new offline snapshot.")
        }
        deleteRecursively(backupDir)
        archiveFile(favoriteId).delete()
        val now = System.currentTimeMillis()
        dao.upsert(
            OfflineSnapshotEntity(
                favoriteId = favoriteId,
                ref = ref,
                status = OfflineStatus.READY,
                downloading = false,
                commitSha = commitSha,
                commitAt = commitAt,
                downloadedAt = now,
                sizeBytes = stats.bytes,
                fileCount = stats.files,
                error = null,
                updatedAt = now,
            ),
        )
    }

    suspend fun markFailed(favoriteId: Long, message: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = dao.get(favoriteId)
        if (existing != null && existing.status == OfflineStatus.READY && snapshotDir(favoriteId).isDirectory) {
            // A failed refresh keeps the previous snapshot usable.
            dao.upsert(existing.copy(downloading = false, error = message, updatedAt = now))
        } else {
            dao.upsert(
                OfflineSnapshotEntity(
                    favoriteId = favoriteId,
                    ref = existing?.ref.orEmpty(),
                    status = OfflineStatus.FAILED,
                    downloading = false,
                    error = message,
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun readySnapshot(favoriteId: Long, refName: String? = null): OfflineSnapshot? =
        withContext(Dispatchers.IO) {
            val row = dao.get(favoriteId) ?: return@withContext null
            if (row.status != OfflineStatus.READY) return@withContext null
            if (refName != null && row.ref != refName) return@withContext null
            if (!snapshotDir(favoriteId).isDirectory) return@withContext null
            row.toModel()
        }

    suspend fun listDirectory(favoriteId: Long, refName: String, path: String): List<RepoEntry>? =
        withContext(Dispatchers.IO) {
            readySnapshot(favoriteId, refName) ?: return@withContext null
            val dir = resolveInSnapshot(favoriteId, path) ?: return@withContext null
            if (!dir.isDirectory) return@withContext null
            val children = dir.listFiles() ?: return@withContext emptyList()
            children.map { file ->
                RepoEntry(
                    name = file.name,
                    path = if (path.isBlank()) file.name else "$path/${file.name}",
                    isDirectory = file.isDirectory,
                    size = if (file.isFile) file.length() else null,
                    lastModifiedAt = file.lastModified().takeIf { it > 0 },
                )
            }
        }

    suspend fun listTree(favoriteId: Long, refName: String): TreeListing? =
        withContext(Dispatchers.IO) {
            readySnapshot(favoriteId, refName) ?: return@withContext null
            val root = runCatching { snapshotDir(favoriteId).canonicalFile }.getOrNull()
                ?: return@withContext null
            if (!root.isDirectory) return@withContext null
            val entries = mutableListOf<RepoEntry>()
            root.walkTopDown().drop(1).forEach { file ->
                val relative = runCatching { file.relativeTo(root).invariantSeparatorsPath }.getOrNull()
                    ?: return@forEach
                if (relative.isBlank()) return@forEach
                entries += RepoEntry(
                    name = file.name,
                    path = relative,
                    isDirectory = file.isDirectory,
                    size = if (file.isFile) file.length() else null,
                    lastModifiedAt = file.lastModified().takeIf { it > 0 },
                )
            }
            TreeListing(entries = entries, truncated = false)
        }

    suspend fun readFile(favoriteId: Long, refName: String, path: String): SnapshotFile? =
        withContext(Dispatchers.IO) {
            readySnapshot(favoriteId, refName) ?: return@withContext null
            val file = resolveInSnapshot(favoriteId, path) ?: return@withContext SnapshotFile.Missing
            if (!file.isFile) return@withContext SnapshotFile.Missing
            val length = file.length()
            if (length > ForgeLimits.MAX_RESPONSE_BYTES) return@withContext SnapshotFile.TooLarge(length)
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@withContext SnapshotFile.Missing
            SnapshotFile.Found(bytes, bytes.size.toLong())
        }

    /** Streams a local snapshot file to [sink]; returns false if no matching snapshot file exists. */
    suspend fun streamFile(favoriteId: Long, refName: String, path: String, sink: (InputStream) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            readySnapshot(favoriteId, refName) ?: return@withContext false
            val file = resolveInSnapshot(favoriteId, path) ?: return@withContext false
            if (!file.isFile) return@withContext false
            file.inputStream().use { input -> sink(input) }
            true
        }

    suspend fun entryDates(favoriteId: Long, refName: String, entries: List<RepoEntry>): Map<String, Long>? =
        withContext(Dispatchers.IO) {
            readySnapshot(favoriteId, refName) ?: return@withContext null
            val result = mutableMapOf<String, Long>()
            for (entry in entries) {
                val file = resolveInSnapshot(favoriteId, entry.path) ?: continue
                val modified = file.lastModified()
                if (modified > 0) result[entry.path] = modified
            }
            result
        }

    /** Resolves a repository-relative path inside the snapshot, rejecting traversal. */
    private fun resolveInSnapshot(favoriteId: Long, relativePath: String): File? {
        val root = runCatching { snapshotDir(favoriteId).canonicalFile }.getOrNull() ?: return null
        if (!root.isDirectory) return null
        val segments = relativePath.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.any { it == ".." || it.contains('\\') }) return null
        val file = if (segments.isEmpty()) {
            root
        } else {
            runCatching { File(root, segments.joinToString("/")).canonicalFile }.getOrNull() ?: return null
        }
        if (file != root && !file.path.startsWith(root.path + File.separator)) return null
        return file
    }

    private fun deleteRecursively(file: File) {
        if (!file.exists()) return
        runCatching {
            file.walkBottomUp().forEach { item ->
                if (item.isFile || item.isDirectory) item.delete()
            }
        }
    }
}

internal fun OfflineSnapshotEntity.toModel(): OfflineSnapshot = OfflineSnapshot(
    favoriteId = favoriteId,
    ref = ref,
    status = status,
    downloading = downloading,
    commitSha = commitSha,
    commitAt = commitAt,
    downloadedAt = downloadedAt,
    sizeBytes = sizeBytes,
    fileCount = fileCount,
    error = error,
    updatedAt = updatedAt,
)
