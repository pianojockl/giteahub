package org.pianojockl.giteahub.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.pianojockl.giteahub.data.cache.DirectoryCacheCodec
import org.pianojockl.giteahub.data.model.RepoEntry

class DirectoryCacheCodecTest {

    @Test
    fun roundTripsEntries() {
        val entries = listOf(
            RepoEntry("src", "src", isDirectory = true, size = null),
            RepoEntry("README.md", "README.md", isDirectory = false, size = 1234),
            RepoEntry("vendor", "vendor", isDirectory = false, size = 0, isSubmodule = true),
        )
        val encoded = DirectoryCacheCodec.encode(entries)
        val decoded = DirectoryCacheCodec.decode(encoded)
        assertEquals(entries, decoded)
    }

    @Test
    fun rejectsBrokenJson() {
        assertNull(DirectoryCacheCodec.decode("not json"))
        assertNull(DirectoryCacheCodec.decode("{}"))
    }
}
