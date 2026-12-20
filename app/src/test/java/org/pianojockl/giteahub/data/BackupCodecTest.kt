package org.pianojockl.giteahub.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.pianojockl.giteahub.data.backup.BackupAccount
import org.pianojockl.giteahub.data.backup.BackupCodec
import org.pianojockl.giteahub.data.backup.BackupData
import org.pianojockl.giteahub.data.backup.BackupDraft
import org.pianojockl.giteahub.data.backup.BackupFavorite

class BackupCodecTest {

    @Test
    fun roundTripsSettingsAccountsFavoritesAndDrafts() {
        val data = BackupData(
            settings = mapOf("theme_mode" to "MOCHA", "repo_sort_field" to "STARS"),
            accounts = listOf(BackupAccount("GITHUB", "https://github.com", "me")),
            favorites = listOf(
                BackupFavorite(
                    kind = "GITEA",
                    serverUrl = "https://gitea.example.com",
                    owner = "owner",
                    repo = "repo",
                    repoKey = "gitea|https://gitea.example.com|owner|repo",
                    accountKind = "GITEA",
                    accountServerUrl = "https://gitea.example.com",
                    accountUsername = "me",
                    description = "Line 1\nLine \"2\"",
                    defaultBranch = "main",
                    htmlUrl = "https://gitea.example.com/owner/repo",
                    updatedAt = 100L,
                    lastCommitAt = 200L,
                    lastCommitSha = "abc",
                    lastCommitTitle = "Latest",
                    lastCommitAuthor = "Alice",
                    fetchedAt = 300L,
                    lastError = null,
                    addedAt = 50L,
                    sizeKb = 42L,
                    stars = 7L,
                    forks = 3L,
                ),
            ),
            drafts = listOf(
                BackupDraft(
                    favoriteKey = "gitea|https://gitea.example.com|owner|repo",
                    branch = "main",
                    path = "docs/a.md",
                    baseSha = "blob-sha",
                    text = "# Draft\nwith unicode: Grüße",
                    updatedAt = 400L,
                ),
            ),
        )
        val json = BackupCodec.encode(data)
        assertEquals(data, BackupCodec.decode(json))
    }

    @Test
    fun rejectsInvalidOrForeignFiles() {
        assertNull(BackupCodec.decode("not json"))
        assertNull(BackupCodec.decode("{}"))
        assertNull(BackupCodec.decode("""{"app":"other","version":1}"""))
        assertNull(BackupCodec.decode("""{"app":"giteahub","version":99}"""))
    }
}
