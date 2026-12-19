package org.pianojockl.giteahub.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.FileSortField
import org.pianojockl.giteahub.data.model.ForgeKind
import org.pianojockl.giteahub.data.model.SortDirection

class FavoriteSortTest {

    private fun favorite(
        id: Long,
        repo: String,
        lastCommit: Long? = null,
        updated: Long? = null,
        owner: String = "owner",
        sizeKb: Long = 0,
    ) = Favorite(
        id = id,
        kind = ForgeKind.GITHUB,
        serverUrl = "https://github.com",
        owner = owner,
        repo = repo,
        accountId = null,
        description = "",
        defaultBranch = "main",
        htmlUrl = "",
        updatedAt = updated,
        lastCommitAt = lastCommit,
        lastCommitSha = null,
        lastCommitTitle = null,
        lastCommitAuthor = null,
        fetchedAt = 0,
        lastError = null,
        addedAt = 0,
        sizeKb = sizeKb,
    )

    @Test
    fun mergesForgesAndSortsByCommitThenFallback() {
        val sorted = sortFavorites(
            listOf(
                favorite(1, "metadata-only", lastCommit = null, updated = 500),
                favorite(2, "old-commit", lastCommit = 100, updated = 900),
                favorite(3, "new-commit", lastCommit = 800, updated = 100),
                favorite(4, "tie-b", lastCommit = 500, owner = "b"),
                favorite(5, "tie-a", lastCommit = 500, owner = "a"),
                favorite(6, "approx-recent", lastCommit = null, updated = 950),
            ),
        )
        assertEquals(listOf(6L, 3L, 5L, 4L, 1L, 2L), sorted.map { it.id })
        assertTrue(sorted[0].isApproximate)
        assertTrue(sorted[5].isApproximate.not())
    }

    @Test
    fun sortsRepositoriesByNameAndSizeBothWays() {
        val items = listOf(
            favorite(1, "zeta", sizeKb = 20, owner = "b"),
            favorite(2, "alpha", sizeKb = 300, owner = "a"),
            favorite(3, "middle", sizeKb = 100, owner = "a"),
            favorite(4, "beta", sizeKb = 100, owner = "a"),
        )
        assertEquals(
            listOf("alpha", "beta", "middle", "zeta"),
            sortFavorites(items, FileSortField.NAME, SortDirection.ASCENDING).map { it.repo },
        )
        assertEquals(
            listOf("zeta", "middle", "beta", "alpha"),
            sortFavorites(items, FileSortField.NAME, SortDirection.DESCENDING).map { it.repo },
        )
        assertEquals(
            listOf("zeta", "beta", "middle", "alpha"),
            sortFavorites(items, FileSortField.SIZE, SortDirection.ASCENDING).map { it.repo },
        )
        assertEquals(
            listOf("alpha", "beta", "middle", "zeta"),
            sortFavorites(items, FileSortField.SIZE, SortDirection.DESCENDING).map { it.repo },
        )
    }
}
