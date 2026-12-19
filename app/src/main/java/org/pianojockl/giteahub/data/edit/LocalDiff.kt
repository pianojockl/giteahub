package org.pianojockl.giteahub.data.edit

enum class DiffLineType { CONTEXT, ADDED, REMOVED }

data class DiffLine(val type: DiffLineType, val text: String)

data class LocalDiffResult(
    val lines: List<DiffLine>,
    val additions: Int,
    val deletions: Int,
)

/**
 * Lightweight preview diff for the editor. It trims the common prefix and suffix
 * and shows the changed middle block with a few lines of context. This is deliberately
 * simpler than a full Myers diff and is only used for the local pre-commit preview;
 * committed diffs come from the forge.
 */
object LocalDiff {
    fun preview(original: String, edited: String, context: Int = 3): LocalDiffResult {
        if (original == edited) return LocalDiffResult(emptyList(), 0, 0)
        val oldLines = splitLines(original)
        val newLines = splitLines(edited)
        val minSize = minOf(oldLines.size, newLines.size)
        var prefix = 0
        while (prefix < minSize && oldLines[prefix] == newLines[prefix]) prefix++
        var suffix = 0
        while (suffix < minSize - prefix &&
            oldLines[oldLines.size - 1 - suffix] == newLines[newLines.size - 1 - suffix]
        ) {
            suffix++
        }
        val oldMiddle = oldLines.subList(prefix, oldLines.size - suffix)
        val newMiddle = newLines.subList(prefix, newLines.size - suffix)
        val lines = mutableListOf<DiffLine>()
        for (i in maxOf(0, prefix - context) until prefix) {
            lines += DiffLine(DiffLineType.CONTEXT, oldLines[i])
        }
        oldMiddle.forEach { lines += DiffLine(DiffLineType.REMOVED, it) }
        newMiddle.forEach { lines += DiffLine(DiffLineType.ADDED, it) }
        val afterStart = oldLines.size - suffix
        for (i in afterStart until minOf(oldLines.size, afterStart + context)) {
            lines += DiffLine(DiffLineType.CONTEXT, oldLines[i])
        }
        return LocalDiffResult(lines = lines, additions = newMiddle.size, deletions = oldMiddle.size)
    }

    private fun splitLines(text: String): List<String> {
        // Treat a single final newline as a line terminator rather than an extra empty line.
        val normalized = text.removeSuffix("\n")
        return if (normalized.isEmpty()) emptyList() else normalized.split('\n')
    }
}
