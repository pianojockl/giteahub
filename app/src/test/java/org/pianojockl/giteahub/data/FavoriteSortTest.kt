package org.pianojockl.giteahub.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.RepoSortField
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
        stars: Long = 0,
        forks: Long = 0,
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
        stars = stars,
        forks = forks,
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
            sortFavorites(items, RepoSortField.NAME, SortDirection.ASCENDING).map { it.repo },
        )
        assertEquals(
            listOf("zeta", "middle", "beta", "alpha"),
            sortFavorites(items, RepoSortField.NAME, SortDirection.DESCENDING).map { it.repo },
        )
        assertEquals(
            listOf("zeta", "beta", "middle", "alpha"),
            sortFavorites(items, RepoSortField.SIZE, SortDirection.ASCENDING).map { it.repo },
        )
        assertEquals(
            listOf("alpha", "beta", "middle", "zeta"),
            sortFavorites(items, RepoSortField.SIZE, SortDirection.DESCENDING).map { it.repo },
        )
    }
    @Test
    fun sortsRepositoriesByStarsAndForks() {
        val items = listOf(
            favorite(1, "zeta", stars = 20, forks = 5, owner = "b"),
            favorite(2, "alpha", stars = 300, forks = 8, owner = "a"),
            favorite(3, "beta", stars = 20, forks = 2, owner = "a"),
        )
        assertEquals(
            listOf("alpha", "beta", "zeta"),
            sortFavorites(items, RepoSortField.STARS, SortDirection.DESCENDING).map { it.repo },
        )
        // Equal star counts fall back to A-Z even in ascending order.
        assertEquals(
            listOf("beta", "zeta", "alpha"),
            sortFavorites(items, RepoSortField.STARS, SortDirection.ASCENDING).map { it.repo },
        )
        assertEquals(
            listOf("alpha", "zeta", "beta"),
            sortFavorites(items, RepoSortField.FORKS, SortDirection.DESCENDING).map { it.repo },
        )
        assertEquals(
            listOf("beta", "zeta", "alpha"),
            sortFavorites(items, RepoSortField.FORKS, SortDirection.ASCENDING).map { it.repo },
        )
    }

}
