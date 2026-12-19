package org.pianojockl.giteahub.data.forge

import kotlinx.serialization.json.JsonObject
import org.pianojockl.giteahub.data.model.CommitDetail
import org.pianojockl.giteahub.data.model.CommitFile

/** Parses the metadata shared by GitHub's commit JSON and Gitea's git commit JSON. */
internal fun parseCommitDetailMeta(obj: JsonObject): CommitDetail? {
    val sha = obj.str("sha") ?: return null
    val commit = obj.obj("commit") ?: return null
    val message = commit.str("message") ?: ""
    val author = commit.obj("author")
    val committer = commit.obj("committer")
    val date = parseDate(committer?.str("date"))
        ?: parseDate(author?.str("date"))
        ?: parseDate(obj.str("created"))
        ?: 0L
    val authorName = committer?.str("name")?.takeIf { it.isNotBlank() } ?: author?.str("name").orEmpty()
    return CommitDetail(
        sha = sha,
        title = message.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "(no commit message)" },
        message = message,
        authorName = authorName,
        date = date,
        htmlUrl = obj.str("html_url").orEmpty(),
        files = emptyList(),
    )
}

internal fun parseGithubCommitFiles(obj: JsonObject): List<CommitFile> {
    val array = obj.arr("files") ?: return emptyList()
    return array.mapNotNull { element ->
        val file = element as? JsonObject ?: return@mapNotNull null
        val filename = file.str("filename") ?: return@mapNotNull null
        val additions = (file.long("additions") ?: 0L).toInt()
        val deletions = (file.long("deletions") ?: 0L).toInt()
        val changes = (file.long("changes") ?: (additions + deletions).toLong()).toInt()
        val patch = file.str("patch")
        CommitFile(
            filename = filename,
            previousFilename = file.str("previous_filename"),
            status = file.str("status") ?: "modified",
            additions = additions,
            deletions = deletions,
            changes = changes,
            patch = patch,
            binary = patch == null && changes == 0,
        )
    }
}

/** A parsed Gitea commit: metadata from the JSON endpoint plus files from the `.diff` endpoint. */
internal fun parseGiteaCommit(obj: JsonObject, diffText: String): CommitDetail? {
    val meta = parseCommitDetailMeta(obj) ?: return null
    return meta.copy(files = parseUnifiedDiff(diffText))
}

/** Splits a unified git diff into per-file entries with patches, status and line counts. */
internal fun parseUnifiedDiff(diffText: String): List<CommitFile> {
    val files = mutableListOf<CommitFile>()
    var state: DiffFileState? = null

    fun finish() {
        state?.let { if (it.touched) files.add(it.build()) }
        state = null
    }

    for (line in diffText.lineSequence()) {
        if (line.startsWith("diff --git ")) {
            finish()
            state = DiffFileState.fromHeader(line)
            continue
        }
        val current = state ?: continue

        if (!current.inHunks) {
            when {
                line.startsWith("new file mode") -> {
                    current.status = "added"
                    current.touched = true
                }
                line.startsWith("deleted file mode") -> {
                    current.status = "removed"
                    current.touched = true
                }
                line.startsWith("rename from ") -> {
                    current.status = "renamed"
                    current.renameFrom = unquoteGitPath(line.removePrefix("rename from ").trim())
                    current.touched = true
                }
                line.startsWith("rename to ") -> {
                    current.status = "renamed"
                    current.renameTo = unquoteGitPath(line.removePrefix("rename to ").trim())
                    current.touched = true
                }
                line.startsWith("Binary files ") || line == "GIT binary patch" -> {
                    current.binary = true
                    current.touched = true
                }
                line.startsWith("--- ") -> {
                    current.oldPath = cleanDiffPath(line.removePrefix("--- ").trim())
                    current.touched = true
                }
                line.startsWith("+++ ") -> {
                    current.newPath = cleanDiffPath(line.removePrefix("+++ ").trim())
                    current.touched = true
                }
                line.startsWith("@@") -> {
                    current.inHunks = true
                    current.touched = true
                    current.patchLines.add(line)
                }
            }
        } else {
            current.patchLines.add(line)
            when {
                line.startsWith("+") -> current.additions++
                line.startsWith("-") -> current.deletions++
            }
        }
    }
    finish()
    return files
}

private class DiffFileState(
    var headerOld: String?,
    var headerNew: String?,
) {
    var oldPath: String? = null
    var newPath: String? = null
    var renameFrom: String? = null
    var renameTo: String? = null
    var status: String? = null
    var binary: Boolean = false
    var inHunks: Boolean = false
    var touched: Boolean = false
    var additions: Int = 0
    var deletions: Int = 0
    val patchLines: MutableList<String> = mutableListOf()

    fun build(): CommitFile {
        val resolvedStatus = status ?: when {
            newPath != null && oldPath == null -> "added"
            oldPath != null && newPath == null -> "removed"
            oldPath != null && newPath != null && oldPath != newPath -> "renamed"
            else -> "modified"
        }
        val filename = when (resolvedStatus) {
            "removed" -> oldPath ?: renameFrom ?: headerOld ?: newPath ?: renameTo ?: headerNew.orEmpty()
            else -> newPath ?: renameTo ?: headerNew ?: oldPath ?: renameFrom ?: headerOld.orEmpty()
        }
        val previous = if (resolvedStatus == "renamed") {
            renameFrom ?: oldPath ?: headerOld
        } else {
            null
        }
        return CommitFile(
            filename = filename,
            previousFilename = previous?.takeIf { it != filename },
            status = resolvedStatus,
            additions = additions,
            deletions = deletions,
            changes = additions + deletions,
            patch = if (patchLines.isEmpty()) null else patchLines.joinToString("\n"),
            binary = binary,
        )
    }

    companion object {
        fun fromHeader(line: String): DiffFileState {
            val rest = line.removePrefix("diff --git ").trim()
            val separator = rest.indexOf(" b/")
            return if (separator > 0) {
                DiffFileState(
                    headerOld = rest.substring(0, separator).removePrefix("a/"),
                    headerNew = rest.substring(separator + 3),
                )
            } else {
                val parts = rest.split(' ').filter { it.isNotBlank() }
                DiffFileState(
                    headerOld = parts.getOrNull(0)?.removePrefix("a/"),
                    headerNew = parts.getOrNull(1)?.removePrefix("b/"),
                )
            }
        }
    }
}

private fun cleanDiffPath(raw: String): String? {
    if (raw == "/dev/null") return null
    var path = unquoteGitPath(raw)
    if (path.startsWith("a/") || path.startsWith("b/")) path = path.substring(2)
    return path.ifBlank { null }
}

private fun unquoteGitPath(raw: String): String {
    if (raw.length < 2 || !raw.startsWith("\"") || !raw.endsWith("\"")) return raw
    return raw.substring(1, raw.length - 1)
        .replace("\\\"", "\"")
        .replace("\\\\", "\\")
}
