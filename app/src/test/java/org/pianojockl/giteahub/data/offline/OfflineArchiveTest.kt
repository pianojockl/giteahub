package org.pianojockl.giteahub.data.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OfflineArchiveTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun zip(name: String, entries: Map<String, String>): File {
        val file = File(temp.root, name)
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (path, text) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return file
    }

    @Test
    fun stripsSingleWrapperDirectoryAndExtractsFiles() {
        val archive = zip(
            "repo.zip",
            mapOf(
                "owner-repo-abc123/README.md" to "# Hello",
                "owner-repo-abc123/src/Main.kt" to "fun main() {}",
            ),
        )
        val target = File(temp.root, "out")
        val stats = OfflineArchive.extract(archive, target)
        assertEquals(2, stats.files)
        assertEquals("# Hello", File(target, "README.md").readText())
        assertEquals("fun main() {}", File(target, "src/Main.kt").readText())
        assertFalse(File(target, "owner-repo-abc123").exists())
    }

    @Test
    fun keepsRootFilesWhenThereIsNoWrapper() {
        val archive = zip("flat.zip", mapOf("a.txt" to "A", "b.txt" to "B"))
        val target = File(temp.root, "flat")
        OfflineArchive.extract(archive, target)
        assertEquals("A", File(target, "a.txt").readText())
        assertEquals("B", File(target, "b.txt").readText())
    }

    @Test
    fun rejectsTraversalAbsoluteAndBackslashPaths() {
        val badNames = listOf(
            "../evil.txt",
            "repo/../../evil.txt",
            "/etc/passwd",
            "repo\\..\\evil.txt",
        )
        badNames.forEachIndexed { index, name ->
            val archive = zip("bad$index.zip", mapOf(name to "nope", "repo/good.txt" to "ok"))
            val target = File(temp.root, "bad$index")
            var threw = false
            try {
                OfflineArchive.extract(archive, target)
            } catch (e: ArchiveException) {
                threw = true
            }
            assertTrue("expected ArchiveException for $name", threw)
            assertFalse(File(temp.root, "evil.txt").exists())
        }
    }

    @Test
    fun copyLimitedStopsOversizedDownloads() {
        val output = ByteArrayOutputStream()
        var threw = false
        try {
            OfflineArchive.copyLimited(ByteArrayInputStream(ByteArray(100)), output, maxBytes = 50)
        } catch (e: ArchiveException) {
            threw = true
        }
        assertTrue(threw)
    }
}
