package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonObject
import org.pianojockl.giteahub.data.FileTypes
import org.pianojockl.giteahub.data.model.EditCommitResult
import org.pianojockl.giteahub.data.model.EditableFile
import org.pianojockl.giteahub.data.model.FileMetadata
import org.pianojockl.giteahub.data.model.PullRequestResult
import java.util.Base64

internal fun encodeBase64Utf8(text: String): String =
    Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))

/** Parses the contents response shared by GitHub and Gitea into an editable text file. */
internal fun parseEditableFile(obj: JsonObject, branch: String, path: String): EditableFile {
    val type = obj.str("type")
    if (type != null && type != "file") {
        throw ForgeException(null, "Only text files can be edited.")
    }
    val size = obj.long("size")
    if (size != null && size > EditLimits.MAX_EDIT_BYTES) {
        throw ForgeException(null, "Files larger than 512 KB cannot be edited in GiteaHub.")
    }
    val sha = obj.str("sha")?.takeIf { it.isNotBlank() }
        ?: throw ForgeException(null, "The forge did not return a file SHA for this file.")
    val content = obj.str("content")
        ?: throw ForgeException(null, "This file is too large to edit through the forge API.")
    val bytes = runCatching { Base64.getMimeDecoder().decode(content) }
        .getOrElse { throw ForgeException(null, "The forge returned invalid file content.") }
    if (bytes.size > EditLimits.MAX_EDIT_BYTES) {
        throw ForgeException(null, "Files larger than 512 KB cannot be edited in GiteaHub.")
    }
    val text = FileTypes.decodeUtf8(bytes)
        ?: throw ForgeException(null, "Binary or non-UTF-8 files cannot be edited as text.")
    return EditableFile(branch = branch, path = path, sha = sha, text = text)
}

internal fun parseFileMetadata(obj: JsonObject): FileMetadata {
    val type = obj.str("type")
    val isFile = type == null || type == "file"
    val sha = obj.str("sha")?.takeIf { it.isNotBlank() }
        ?: throw ForgeException(null, "The forge did not return a file SHA for this file.")
    return FileMetadata(sha = sha, size = obj.long("size") ?: 0L, isFile = isFile)
}

internal fun parsePullRequest(obj: JsonObject): PullRequestResult {
    val url = obj.str("html_url").orEmpty().ifBlank { obj.str("url").orEmpty() }
    val number = obj.long("number")?.toInt()
    if (url.isBlank() && number == null) {
        throw ForgeException(null, "The forge did not return pull request details.")
    }
    return PullRequestResult(url = url, number = number)
}

internal fun parseEditCommitResponse(obj: JsonObject): EditCommitResult {
    val commit = obj.obj("commit")
        ?: throw ForgeException(null, "The forge did not return a commit for the edit.")
    val commitSha = commit.str("sha")?.takeIf { it.isNotBlank() }
        ?: throw ForgeException(null, "The forge did not return a commit SHA for the edit.")
    return EditCommitResult(
        commitSha = commitSha,
        contentSha = obj.obj("content")?.str("sha").orEmpty(),
        commitUrl = commit.str("html_url")?.takeIf { it.isNotBlank() },
    )
}
