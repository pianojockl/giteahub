package org.pianojockl.giteahub.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.giteahub.data.db.GiteaHubDatabase

data class CacheCategory(
    val id: String,
    val title: String,
    val description: String,
    val bytes: Long,
    val entries: Long,
)

/** Reports and clears the app's persistent caches. Offline snapshots are managed separately. */
class CacheManager(
    private val database: GiteaHubDatabase,
    private val fileCache: FileCacheStore,
) {

    suspend fun stats(): List<CacheCategory> = withContext(Dispatchers.IO) {
        val c = database.cacheDao()
        val d = database.draftDao()
        listOf(
            CacheCategory(
                id = ID_DIRECTORIES,
                title = "Directory listings",
                description = "Folder contents cached while browsing. Re-downloaded when needed.",
                bytes = c.directoryBytes(),
                entries = c.directoryCount(),
            ),
            CacheCategory(
                id = ID_FILES,
                title = "Files & images",
                description = "README, Markdown, source and image previews. Limited by the cache limit in Settings with LRU eviction.",
                bytes = c.fileBytes(),
                entries = c.fileCount(),
            ),
            CacheCategory(
                id = ID_DATES,
                title = "Modified dates",
                description = "Last-commit dates used for Last modified sorting. Clearing makes them load again.",
                bytes = c.pathDateBytes(),
                entries = c.pathDateCount(),
            ),
            CacheCategory(
                id = ID_TREES,
                title = "File trees",
                description = "Recursive repository trees used by the Find file dialog.",
                bytes = c.treeBytes(),
                entries = c.treeCount(),
            ),
            CacheCategory(
                id = ID_HISTORY,
                title = "Commit history pages",
                description = "Cached commit lists shown in History and prefetched for offline snapshots.",
                bytes = c.commitPageBytes(),
                entries = c.commitPageCount(),
            ),
            CacheCategory(
                id = ID_DIFFS,
                title = "Commit diffs",
                description = "Cached commit details and patches; immutable per commit SHA.",
                bytes = c.commitDetailBytes(),
                entries = c.commitDetailCount(),
            ),
            CacheCategory(
                id = ID_DRAFTS,
                title = "Local edit drafts",
                description = "Uncommitted edits stored per favorite, branch and path. Clearing discards them.",
                bytes = d.bytes(),
                entries = d.count(),
            ),
        )
    }

    suspend fun clear(id: String) = withContext(Dispatchers.IO) {
        val c = database.cacheDao()
        when (id) {
            ID_DIRECTORIES -> c.clearDirectories()
            ID_FILES -> {
                fileCache.clear()
                c.clearFiles()
            }
            ID_DATES -> c.clearPathDates()
            ID_TREES -> c.clearTrees()
            ID_HISTORY -> c.clearCommitPages()
            ID_DIFFS -> c.clearCommitDetails()
            ID_DRAFTS -> database.draftDao().clearAll()
        }
    }

    /** Clears all regenerable caches; local edit drafts and offline snapshots are kept. */
    suspend fun clearAllCaches() = withContext(Dispatchers.IO) {
        val c = database.cacheDao()
        c.clearDirectories()
        fileCache.clear()
        c.clearFiles()
        c.clearPathDates()
        c.clearTrees()
        c.clearCommitPages()
        c.clearCommitDetails()
    }

    companion object {
        const val ID_DIRECTORIES = "directories"
        const val ID_FILES = "files"
        const val ID_DATES = "dates"
        const val ID_TREES = "trees"
        const val ID_HISTORY = "history"
        const val ID_DIFFS = "diffs"
        const val ID_DRAFTS = "drafts"
    }
}
