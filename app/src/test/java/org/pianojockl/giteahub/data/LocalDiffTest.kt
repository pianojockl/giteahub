package org.pianojockl.giteahub.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.pianojockl.giteahub.data.edit.DiffLineType
import org.pianojockl.giteahub.data.edit.LocalDiff

class LocalDiffTest {

    @Test
    fun unchangedTextHasNoDiff() {
        val diff = LocalDiff.preview("a\nb\n", "a\nb\n")
        assertTrue(diff.lines.isEmpty())
        assertEquals(0, diff.additions)
        assertEquals(0, diff.deletions)
    }

    @Test
    fun appendsLinesWithContext() {
        val diff = LocalDiff.preview("one\ntwo\n", "one\ntwo\nthree\nfour\n")
        assertEquals(2, diff.additions)
        assertEquals(0, diff.deletions)
        assertEquals(DiffLineType.CONTEXT, diff.lines.first().type)
        assertEquals(2, diff.lines.count { it.type == DiffLineType.ADDED })
        assertEquals("three", diff.lines.first { it.type == DiffLineType.ADDED }.text)
    }

    @Test
    fun replacesChangedMiddleBlock() {
        val original = (1..10).joinToString("\n") { "line $it" }
        val edited = original.replace("line 5", "line five")
        val diff = LocalDiff.preview(original, edited, context = 2)
        assertEquals(1, diff.additions)
        assertEquals(1, diff.deletions)
        assertTrue(diff.lines.any { it.type == DiffLineType.REMOVED && it.text == "line 5" })
        assertTrue(diff.lines.any { it.type == DiffLineType.ADDED && it.text == "line five" })
        assertTrue(diff.lines.any { it.type == DiffLineType.CONTEXT && it.text == "line 3" })
        assertTrue(diff.lines.none { it.type == DiffLineType.CONTEXT && it.text == "line 1" })
    }

    @Test
    fun emptyFileToContentIsAllAdditions() {
        val diff = LocalDiff.preview("", "hello\nworld")
        assertEquals(2, diff.additions)
        assertEquals(0, diff.deletions)
        assertEquals(listOf("hello", "world"), diff.lines.map { it.text })
    }
}
