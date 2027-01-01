package org.pianojockl.giteahub.data

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FileCacheStoreTest {

    private val dir: File = Files.createTempDirectory("giteahub-file-cache-test").toFile()
    private val store = FileCacheStore(dir)

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun roundTripsLargePayloadOnFilesystem() {
        val key = store.keyFor(1L, "main", "PLAN.md")
        val bytes = ByteArray(5 * 1024 * 1024) { (it % 251).toByte() }
        assertTrue(store.write(key, bytes))
        assertArrayEquals(bytes, store.read(key))
        store.delete(key)
        assertNull(store.read(key))
    }

    @Test
    fun keysAreStableSafeAndDistinct() {
        val a = store.keyFor(1L, "main", "docs/read me.md")
        val b = store.keyFor(1L, "main", "docs/read me.md")
        val c = store.keyFor(1L, "main", "docs/other.md")
        assertEquals(a, b)
        assertFalse(a == c)
        assertTrue(a.matches(Regex("[0-9a-f]{64}")))
    }

    @Test
    fun clearRemovesAllCachedFiles() {
        val key = store.keyFor(2L, "dev", "a.txt")
        store.write(key, "hello".toByteArray())
        store.clear()
        assertNull(store.read(key))
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }
}
