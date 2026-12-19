package org.pianojockl.giteahub.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.pianojockl.giteahub.data.model.FileSort
import org.pianojockl.giteahub.data.model.FileSortField
import org.pianojockl.giteahub.data.model.RepoEntry
import org.pianojockl.giteahub.data.model.SortDirection
import org.pianojockl.giteahub.data.model.sortRepoEntries

class FileSortTest {

    private val dirA = RepoEntry("dirA", "dirA", isDirectory = true, size = null)
    private val dirB = RepoEntry("dirB", "dirB", isDirectory = true, size = null)
    private val fileSmall = RepoEntry("fileSmall", "fileSmall", isDirectory = false, size = 10)
    private val fileBig = RepoEntry("fileBig", "fileBig", isDirectory = false, size = 100)
    private val fileNull = RepoEntry("fileNull", "fileNull", isDirectory = false, size = null)
    private val entries = listOf(fileSmall, dirB, fileNull, dirA, fileBig)

    private fun names(field: FileSortField, direction: SortDirection, dates: Map<String, Long> = emptyMap()) =
        sortRepoEntries(entries, FileSort(field, direction), dates).map { it.name }

    @Test
    fun foldersStayFirstAndNameSortsBothWays() {
        assertEquals(
            listOf("dirA", "dirB", "fileBig", "fileNull", "fileSmall"),
            names(FileSortField.NAME, SortDirection.ASCENDING),
        )
        assertEquals(
            listOf("dirB", "dirA", "fileSmall", "fileNull", "fileBig"),
            names(FileSortField.NAME, SortDirection.DESCENDING),
        )
    }

    @Test
    fun sizeSortsKnownSizesAndKeepsUnknownLast() {
        assertEquals(
            listOf("dirA", "dirB", "fileSmall", "fileBig", "fileNull"),
            names(FileSortField.SIZE, SortDirection.ASCENDING),
        )
        // Directories have no size, so they stay alphabetical; unknown file sizes remain last.
        assertEquals(
            listOf("dirA", "dirB", "fileBig", "fileSmall", "fileNull"),
            names(FileSortField.SIZE, SortDirection.DESCENDING),
        )
    }

    @Test
    fun lastModifiedUsesDatesAndKeepsMissingDatesLast() {
        val dates = mapOf(
            "dirA" to 200L,
            "dirB" to 300L,
            "fileSmall" to 100L,
            "fileBig" to 100L,
            // fileNull intentionally missing
        )
        assertEquals(
            listOf("dirA", "dirB", "fileBig", "fileSmall", "fileNull"),
            names(FileSortField.LAST_MODIFIED, SortDirection.ASCENDING, dates),
        )
        // Equal timestamps fall back to A-Z even in descending order.
        assertEquals(
            listOf("dirB", "dirA", "fileBig", "fileSmall", "fileNull"),
            names(FileSortField.LAST_MODIFIED, SortDirection.DESCENDING, dates),
        )
    }

    @Test
    fun directionReverses() {
        assertEquals(SortDirection.DESCENDING, SortDirection.ASCENDING.reversed())
        assertEquals(SortDirection.ASCENDING, SortDirection.DESCENDING.reversed())
    }
}
