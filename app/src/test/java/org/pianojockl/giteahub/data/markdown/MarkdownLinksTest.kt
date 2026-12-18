package org.pianojockl.giteahub.data.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownLinksTest {

    @Test
    fun resolvesRelativeAndRootPaths() {
        assertEquals("docs/img/a b.png", MarkdownLinks.resolveRelativePath("docs/guide/intro.md", "../img/a%20b.png"))
        assertEquals("assets/logo.png", MarkdownLinks.resolveRelativePath("README.md", "/assets/logo.png"))
        assertEquals("docs", MarkdownLinks.resolveRelativePath("docs/readme.md", "."))
        assertEquals("", MarkdownLinks.resolveRelativePath("README.md", "/"))
        assertNull(MarkdownLinks.resolveRelativePath("README.md", "../../outside.md"))
    }

    @Test
    fun rewritesRelativeLinksAndImages() {
        val markdown = "See [guide](guide.md#start) and ![logo](img/logo.png)."
        val rewritten = MarkdownLinks.rewrite(markdown, "docs/README.md")
        assertTrue(rewritten.contains("giteahub-open://file?path=docs%2Fguide.md#start"))
        assertTrue(rewritten.contains("giteahub-image://file?path=docs%2Fimg%2Flogo.png"))

        val target = MarkdownLinks.internalTarget("giteahub-open://file?path=docs%2Fguide.md#start")
        assertEquals(InternalTarget("docs/guide.md", "start"), target)
        assertEquals("docs/img/logo.png", MarkdownLinks.imageSource("giteahub-image://file?path=docs%2Fimg%2Flogo.png"))
    }

    @Test
    fun leavesExternalLinksAndCodeAlone() {
        val markdown = """
            [site](https://example.com/page)
            [mail](mailto:me@example.com)
            `[inline](relative.md)`
            ```md
            [fenced](relative.md)
            ![fenced](image.png)
            ```
        """.trimIndent()
        val rewritten = MarkdownLinks.rewrite(markdown, "README.md")
        assertTrue(rewritten.contains("[site](https://example.com/page)"))
        assertTrue(rewritten.contains("[mail](mailto:me@example.com)"))
        assertTrue(rewritten.contains("`[inline](relative.md)`"))
        assertTrue(rewritten.contains("[fenced](relative.md)"))
        assertTrue(rewritten.contains("![fenced](image.png)"))
        assertFalse(rewritten.contains("giteahub-open://file?path=relative.md"))
    }

    @Test
    fun rewritesReferenceDefinitionsAndPreservesTitles() {
        val markdown = """
            [Logo]: img/logo.png "Logo title"
            [Guide](guide.md "Read it")
        """.trimIndent()
        val rewritten = MarkdownLinks.rewrite(markdown, "docs/index.md")
        assertTrue(rewritten.contains("[Logo]: giteahub-image://file?path=docs%2Fimg%2Flogo.png \"Logo title\""))
        assertTrue(rewritten.contains("[Guide](giteahub-open://file?path=docs%2Fguide.md \"Read it\")"))
    }

    @Test
    fun handlesRootRelativeAndSpaces() {
        val rewritten = MarkdownLinks.rewrite("![pic](/my%20pics/one.png)", "docs/a.md")
        assertTrue(rewritten.contains("giteahub-image://file?path=my%20pics%2Fone.png"))
    }

    @Test
    fun handlesSameDocumentAnchor() {
        val rewritten = MarkdownLinks.rewrite("[top](#intro)", "docs/readme.md")
        val target = MarkdownLinks.internalTarget(rewritten.substringAfter("(").substringBefore(")"))
        assertEquals("docs/readme.md", target?.path)
        assertEquals("intro", target?.fragment)
    }
}
