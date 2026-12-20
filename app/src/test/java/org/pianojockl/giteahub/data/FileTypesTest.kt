package org.pianojockl.giteahub.data

import dev.snipme.highlights.model.SyntaxLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileTypesTest {

    @Test
    fun classifiesFiles() {
        assertTrue(FileTypes.isMarkdown("docs/README.md"))
        assertTrue(FileTypes.isMarkdown("CHANGELOG.MARKDOWN"))
        assertTrue(FileTypes.isImage("assets/photo.JPG"))
        assertFalse(FileTypes.isImage("vector.svg"))
        assertTrue(FileTypes.isPdf("docs/paper.PDF"))
        assertFalse(FileTypes.isPdf("README.md"))
        assertTrue(FileTypes.isKnownBinary("app/release.apk"))
        assertEquals("text/markdown", FileTypes.displayMime("README.md"))
    }

    @Test
    fun mapsLanguages() {
        assertEquals(SyntaxLanguage.KOTLIN, FileTypes.syntaxLanguage("app/Main.kt"))
        assertEquals(SyntaxLanguage.KOTLIN, FileTypes.syntaxLanguage("build.gradle.kts"))
        assertEquals(SyntaxLanguage.PYTHON, FileTypes.syntaxLanguage("tool.py"))
        assertEquals(SyntaxLanguage.DEFAULT, FileTypes.syntaxLanguage("notes.txt"))
    }

    @Test
    fun decodesTextStrictly() {
        assertEquals("hello", FileTypes.decodeUtf8("hello".toByteArray()))
        assertEquals("hi", FileTypes.decodeUtf8(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "hi".toByteArray()))
        assertNull(FileTypes.decodeUtf8(byteArrayOf(0x00, 0x01, 0x02)))
        assertNull(FileTypes.decodeUtf8(byteArrayOf(0xC3.toByte(), 0x28)))
    }
}
