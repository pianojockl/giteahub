package org.pianojockl.giteahub.data.forge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiffParserTest {

    @Test
    fun parsesModificationWithHunks() {
        val diff = """
            diff --git a/src/Main.kt b/src/Main.kt
            index 1111111..2222222 100644
            --- a/src/Main.kt
            +++ b/src/Main.kt
            @@ -1,3 +1,4 @@
             fun main() {
            -    println("old")
            +    println("new")
            +    println("again")
             }
        """.trimIndent()
        val files = parseUnifiedDiff(diff)
        assertEquals(1, files.size)
        val file = files.single()
        assertEquals("src/Main.kt", file.filename)
        assertEquals("modified", file.status)
        assertEquals(2, file.additions)
        assertEquals(1, file.deletions)
        assertEquals(3, file.changes)
        assertNull(file.previousFilename)
        assertFalse(file.binary)
        assertTrue(file.patch!!.startsWith("@@ -1,3 +1,4 @@"))
        // Added lines that look like diff headers must still count as additions inside a hunk.
        assertTrue(file.patch!!.contains("+    println(\"again\")"))
    }

    @Test
    fun parsesAddedRemovedRenamedAndBinaryFiles() {
        val diff = """
            diff --git a/new.txt b/new.txt
            new file mode 100644
            index 0000000..1111111
            --- /dev/null
            +++ b/new.txt
            @@ -0,0 +1,2 @@
            +hello
            +world
            diff --git a/old.txt b/old.txt
            deleted file mode 100644
            index 1111111..0000000
            --- a/old.txt
            +++ /dev/null
            @@ -1 +0,0 @@
            -bye
            diff --git a/before.md b/after.md
            similarity index 92%
            rename from before.md
            rename to after.md
            index 1111111..2222222 100644
            --- a/before.md
            +++ b/after.md
            @@ -1 +1 @@
            -old name
            +new name
            diff --git a/image.png b/image.png
            index 1111111..2222222 100644
            Binary files a/image.png and b/image.png differ
        """.trimIndent()
        val files = parseUnifiedDiff(diff)
        assertEquals(listOf("new.txt", "old.txt", "after.md", "image.png"), files.map { it.filename })
        assertEquals(listOf("added", "removed", "renamed", "modified"), files.map { it.status })
        assertEquals("before.md", files[2].previousFilename)
        assertEquals(2, files[0].additions)
        assertEquals(1, files[1].deletions)
        assertEquals(1, files[2].additions)
        assertTrue(files[3].binary)
        assertNull(files[3].patch)
    }

    @Test
    fun parsesRenameOnlyAndEmptyAddedFile() {
        val diff = """
            diff --git a/old-name.txt b/new-name.txt
            similarity index 100%
            rename from old-name.txt
            rename to new-name.txt
            diff --git a/empty.txt b/empty.txt
            new file mode 100644
            index 0000000..e69de29
        """.trimIndent()
        val files = parseUnifiedDiff(diff)
        assertEquals(2, files.size)
        assertEquals("new-name.txt", files[0].filename)
        assertEquals("old-name.txt", files[0].previousFilename)
        assertEquals("renamed", files[0].status)
        assertNull(files[0].patch)
        assertEquals("empty.txt", files[1].filename)
        assertEquals("added", files[1].status)
        assertNull(files[1].patch)
    }

    @Test
    fun parsesGithubCommitJsonAndFiles() {
        val json = forgeJson.parseToJsonElement(
            """
            {
              "sha": "abc123",
              "html_url": "https://github.com/o/r/commit/abc123",
              "commit": {
                "message": "Fix sorting\n\nMore detail",
                "author": {"name": "Alice", "date": "2026-12-18T10:00:00Z"},
                "committer": {"name": "Bob", "date": "2026-12-18T12:00:00Z"}
              },
              "files": [
                {"filename": "README.md", "status": "modified", "additions": 3, "deletions": 1, "changes": 4, "patch": "@@ -1 +1,3 @@\n-old\n+new"},
                {"filename": "logo.png", "status": "added", "additions": 0, "deletions": 0, "changes": 0}
              ]
            }
            """.trimIndent(),
        ) as kotlinx.serialization.json.JsonObject
        val detail = parseCommitDetailMeta(json)
        assertNotNull(detail)
        assertEquals("Fix sorting", detail!!.title)
        assertEquals("More detail", detail.message.lineSequence().last())
        assertEquals("Bob", detail.authorName)
        val files = parseGithubCommitFiles(json)
        assertEquals(2, files.size)
        assertEquals("README.md", files[0].filename)
        assertEquals(4, files[0].changes)
        assertNotNull(files[0].patch)
        assertTrue(files[1].binary)
        assertNull(files[1].patch)
    }

    @Test
    fun parsesGiteaCommitJsonWithDiff() {
        val json = forgeJson.parseToJsonElement(
            """
            {
              "sha": "def456",
              "html_url": "https://gitea.test/o/r/commit/def456",
              "commit": {
                "message": "Gitea change",
                "author": {"name": "Alice", "date": "2026-12-18T12:34:56+01:00"},
                "committer": {"name": "Alice", "date": "2026-12-18T12:35:00+01:00"}
              }
            }
            """.trimIndent(),
        ) as kotlinx.serialization.json.JsonObject
        val diff = "diff --git a/a.txt b/a.txt\n--- a/a.txt\n+++ b/a.txt\n@@ -1 +1 @@\n-old\n+new\n"
        val detail = parseGiteaCommit(json, diff)
        assertNotNull(detail)
        assertEquals("Gitea change", detail!!.title)
        assertEquals("a.txt", detail.files.single().filename)
        assertEquals(1, detail.files.single().additions)
    }
}
