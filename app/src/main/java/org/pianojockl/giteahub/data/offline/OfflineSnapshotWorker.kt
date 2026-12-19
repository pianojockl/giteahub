package org.pianojockl.giteahub.data.offline

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import org.pianojockl.giteahub.GiteaHubApp
import org.pianojockl.giteahub.data.friendlyMessage

/** Downloads and extracts a favorite's default-branch zip snapshot in the background. */
class OfflineSnapshotWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? GiteaHubApp ?: return Result.failure()
        val container = app.container
        val offline = container.offline
        val repositories = container.repositories
        val favoriteId = inputData.getLong(ARG_OFFLINE_FAVORITE_ID, -1L)
        if (favoriteId <= 0L) return Result.failure()

        val favorite = repositories.favorite(favoriteId)
        if (favorite == null) {
            offline.markFailed(favoriteId, "This favorite no longer exists.")
            return Result.failure()
        }
        val ref = inputData.getString(ARG_OFFLINE_REF).orEmpty().ifBlank { favorite.defaultBranch }
        val archive = offline.archiveFile(favoriteId)
        val workDir = offline.workingDir(favoriteId)

        return try {
            offline.cleanupWorkFiles(favoriteId)
            archive.parentFile?.mkdirs()
            archive.outputStream().buffered().use { output ->
                repositories.streamArchive(favoriteId, ref) { input ->
                    OfflineArchive.copyLimited(input, output, OfflineArchive.MAX_DOWNLOAD_BYTES)
                }
            }
            if (workDir.exists()) workDir.deleteRecursively()
            if (!workDir.mkdirs()) throw ArchiveException("Could not create a working directory for the snapshot.")
            val stats = OfflineArchive.extract(archive, workDir)
            val commit = runCatching { repositories.latestCommit(favoriteId, ref) }.getOrNull()
            offline.finishSnapshot(
                favoriteId = favoriteId,
                ref = ref,
                commitSha = commit?.sha ?: favorite.lastCommitSha,
                commitAt = commit?.date ?: favorite.lastCommitAt,
                stats = stats,
            )
            // Commit metadata for offline History is best-effort; the snapshot is already usable.
            runCatching { repositories.prefetchCommits(favoriteId, ref, pages = OFFLINE_HISTORY_PAGES) }
            Result.success(workDataOf(ARG_OFFLINE_FAVORITE_ID to favoriteId))
        } catch (e: CancellationException) {
            // Do not delete shared working files here: a replacement download may already
            // be using them. Cancellation/removal paths clean up explicitly, and the next
            // worker run cleans leftovers at start.
            throw e
        } catch (e: Exception) {
            offline.cleanupWorkFiles(favoriteId)
            offline.markFailed(favoriteId, friendlyMessage(e))
            Result.failure()
        }
    }

    private companion object {
        const val OFFLINE_HISTORY_PAGES = 3
    }
}
