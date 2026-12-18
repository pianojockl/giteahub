package org.pianojockl.giteahub.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.pianojockl.giteahub.data.model.Favorite
import org.pianojockl.giteahub.data.model.ForgeKind

class FavoriteSortTest {

    private fun favorite(
        id: Long,
        repo: String,
        lastCommit: Long? = null,
        updated: Long? = null,
        owner: String = "owner",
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
}
