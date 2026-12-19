package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class EditSupportTest {

    private fun editableJson(text: String = "hello\n", size: Long = 6): kotlinx.serialization.json.JsonObject =
        buildJsonObject {
            put("type", "file")
            put("sha", "blob-sha")
            put("size", size)
            put("encoding", "base64")
            put("content", Base64.getEncoder().encodeToString(text.toByteArray()))
        }

    @Test
    fun parsesEditableBase64File() {
        val file = parseEditableFile(editableJson(), branch = "main", path = "docs/a.md")
        assertEquals("main", file.branch)
        assertEquals("docs/a.md", file.path)
        assertEquals("blob-sha", file.sha)
        assertEquals("hello\n", file.text)
    }

    @Test
    fun rejectsBinaryOversizedAndNonFileContent() {
        val binary = buildJsonObject {
            put("type", "file")
            put("sha", "s")
            put("content", Base64.getEncoder().encodeToString(byteArrayOf(0, 1, 2)))
        }
        assertTrue(runCatching { parseEditableFile(binary, "main", "a.bin") }.exceptionOrNull() is ForgeException)
        assertTrue(
            runCatching { parseEditableFile(editableJson(size = EditLimits.MAX_EDIT_BYTES + 1L), "main", "big.md") }
                .exceptionOrNull() is ForgeException,
        )
        val directory = buildJsonObject { put("type", "dir"); put("sha", "s") }
        assertTrue(runCatching { parseEditableFile(directory, "main", "docs") }.exceptionOrNull() is ForgeException)
    }

    @Test
    fun parsesCommitResponseAndEncodesUtf8() {
        val response = buildJsonObject {
            put("content", buildJsonObject { put("sha", "new-blob") })
            put(
                "commit",
                buildJsonObject {
                    put("sha", "commit-sha")
                    put("html_url", "https://github.com/o/r/commit/commit-sha")
                },
            )
        }
        val result = parseEditCommitResponse(response)
        assertEquals("commit-sha", result.commitSha)
        assertEquals("new-blob", result.contentSha)
        assertEquals("https://github.com/o/r/commit/commit-sha", result.commitUrl)
        val encoded = encodeBase64Utf8("Grüße\n")
        assertEquals("Grüße\n", String(Base64.getDecoder().decode(JsonPrimitive(encoded).content)))
    }
}
