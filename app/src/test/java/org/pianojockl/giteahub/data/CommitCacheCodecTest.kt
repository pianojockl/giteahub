package org.pianojockl.giteahub.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.pianojockl.giteahub.data.cache.CommitCacheCodec
import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitFile
import org.pianojockl.giteahub.data.model.CommitInfo

class CommitCacheCodecTest {

    @Test
    fun roundTripsCommitPages() {
        val commits = listOf(
            CommitInfo("abc123", "Fix sorting", "Alice", 1_797_595_200_000L, "https://github.com/o/r/commit/abc123"),
            CommitInfo("def456", "Second\nline", "Bob", 0L, ""),
        )
        val decoded = CommitCacheCodec.decodeCommits(CommitCacheCodec.encodeCommits(commits))
        assertEquals(commits, decoded)
        assertNull(CommitCacheCodec.decodeCommits("not json"))
    }

    @Test
    fun roundTripsCommitDetailWithPatchAndBinaryFile() {
        val detail = CommitDetail(
            sha = "abc123",
            title = "Fix sorting",
            message = "Fix sorting\n\nDetails",
            authorName = "Alice",
            date = 1_797_595_200_000L,
            htmlUrl = "https://github.com/o/r/commit/abc123",
            files = listOf(
                CommitFile(
                    filename = "src/Main.kt",
                    status = "modified",
                    additions = 2,
                    deletions = 1,
                    changes = 3,
                    patch = "@@ -1 +1,2 @@\n-old\n+new\n+again",
                    binary = false,
                ),
                CommitFile(
                    filename = "old.md",
                    previousFilename = "before.md",
                    status = "renamed",
                    additions = 0,
                    deletions = 0,
                    changes = 0,
                    patch = null,
                    binary = true,
                ),
            ),
        )
        val decoded = CommitCacheCodec.decodeCommitDetail(CommitCacheCodec.encodeCommitDetail(detail))
        assertEquals(detail, decoded)
        assertTrue(decoded?.files?.get(1)?.binary == true)
        assertNull(CommitCacheCodec.decodeCommitDetail("{}"))
    }
}
