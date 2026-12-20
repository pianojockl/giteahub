package org.pianojockl.giteahub.data.model

import java.util.Locale

enum class FileSortField(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    LAST_MODIFIED("Last modified"),

    ;

    companion object {
        fun fromStorage(value: String?, default: FileSortField = NAME): FileSortField =
            entries.firstOrNull { it.name == value } ?: default
    }
}

enum class RepoSortField(val label: String) {
    LAST_MODIFIED("Last modified"),
    NAME("Name"),
    SIZE("Size"),
    STARS("Stars"),
    FORKS("Forks"),

    ;

    companion object {
        fun fromStorage(value: String?): RepoSortField =
            entries.firstOrNull { it.name == value } ?: LAST_MODIFIED
    }
}

enum class SortDirection(val label: String) {
    ASCENDING("Ascending"),
    DESCENDING("Descending"),

    ;

    fun reversed(): SortDirection = if (this == ASCENDING) DESCENDING else ASCENDING

    companion object {
        fun fromStorage(value: String?, default: SortDirection = ASCENDING): SortDirection =
            entries.firstOrNull { it.name == value } ?: default
    }
}

data class FileSort(
    val field: FileSortField = FileSortField.NAME,
    val direction: SortDirection = SortDirection.ASCENDING,
)

/**
 * Sorts a repository directory the way a file manager does: folders always stay
 * above files, and the selected field/direction orders entries within each group.
 * Entries without a size or modification date are placed after known ones.
 * Ties fall back to name A-Z regardless of direction.
 */
fun sortRepoEntries(
    entries: List<RepoEntry>,
    sort: FileSort,
    modificationDates: Map<String, Long> = emptyMap(),
): List<RepoEntry> {
    val direction = if (sort.direction == SortDirection.ASCENDING) 1 else -1
    return entries.sortedWith { a, b ->
        if (a.isDirectory != b.isDirectory) {
            return@sortedWith if (a.isDirectory) -1 else 1
        }
        val primary = when (sort.field) {
            FileSortField.NAME -> direction * compareNames(a, b)
            FileSortField.SIZE -> compareNullable(a.size, b.size, direction) { x, y -> x.compareTo(y) }
            FileSortField.LAST_MODIFIED -> compareNullable(
                modificationDates[a.path],
                modificationDates[b.path],
                direction,
            ) { x, y -> x.compareTo(y) }
        }
        if (primary != 0) primary else compareNames(a, b)
    }
}

private fun compareNames(a: RepoEntry, b: RepoEntry): Int {
    val folded = a.name.lowercase(Locale.ROOT).compareTo(b.name.lowercase(Locale.ROOT))
    return if (folded != 0) folded else a.name.compareTo(b.name)
}

private inline fun <T : Comparable<T>> compareNullable(
    a: T?,
    b: T?,
    direction: Int,
    compare: (T, T) -> Int,
): Int = when {
    a == null && b == null -> 0
    a == null -> 1
    b == null -> -1
    else -> direction * compare(a, b)
}
