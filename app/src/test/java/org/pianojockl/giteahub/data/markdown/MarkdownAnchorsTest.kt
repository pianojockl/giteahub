package org.pianojockl.giteahub.data.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownAnchorsTest {

    @Test
    fun slugifiesLikeGithub() {
        assertEquals("hello-world", MarkdownAnchors.slugify("Hello, World!"))
        assertEquals("c--c", MarkdownAnchors.slugify("C++ & C#"))
        assertEquals("install-and-run", MarkdownAnchors.slugify("  Install & Run  "))
        assertEquals("uber-grosse", MarkdownAnchors.slugify("Über große"))
        assertEquals("a_b-c", MarkdownAnchors.slugify("A_b C"))
    }

    @Test
    fun deduplicatesRepeatedHeadings() {
        val offsets = MarkdownAnchors.offsets(
            listOf(
                HeadingText(0, "Setup"),
                HeadingText(20, "Usage"),
                HeadingText(40, "Setup"),
                HeadingText(60, "Setup"),
                HeadingText(80, "Setup-1"),
            ),
        )
        assertEquals(0, offsets["setup"])
        assertEquals(20, offsets["usage"])
        assertEquals(40, offsets["setup-1"])
        assertEquals(60, offsets["setup-2"])
        assertEquals(80, offsets["setup-1-1"]) // "setup-1" was already taken by the second "Setup"
        assertEquals(5, offsets.size)
    }

    @Test
    fun normalizesFragmentsCaseAndEncoding() {
        assertEquals("my-heading", MarkdownAnchors.normalizeFragment("#My-Heading"))
        assertEquals("hello-world", MarkdownAnchors.normalizeFragment("Hello%20World"))
        assertEquals("c", MarkdownAnchors.normalizeFragment("C++"))
        assertEquals("", MarkdownAnchors.normalizeFragment("!!!"))
        assertTrue(MarkdownAnchors.offsets(emptyList()).isEmpty())
    }
}
