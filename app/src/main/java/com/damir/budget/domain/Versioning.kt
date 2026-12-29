package com.damir.budget.domain

/** Version tags and numbers for update checks (e.g. "v1.1.0", "1.1.0-debug"). */
object Versioning {
    private val VERSION_REGEX = Regex("""(\d+(?:\.\d+){0,3})""")
    private val LINK_REGEX = Regex("""\[([^\]]+)]\([^)]+\)""")
    private val HEADING_REGEX = Regex("""^#{1,6}\s*""")
    private val EXTRA_BLANK_LINES = Regex("""\n{3,}""")

    fun parse(version: String): List<Int>? {
        val match = VERSION_REGEX.find(version.trim()) ?: return null
        val parts = match.groupValues[1].split('.').map { it.toIntOrNull() ?: return null }
        return parts.ifEmpty { null }
    }

    /**
     * Compares numeric versions: positive if [a] is newer, negative if [b] is newer, 0 if equal.
     * Returns null when either value has no numeric version.
     */
    fun compare(a: String, b: String): Int? {
        val pa = parse(a) ?: return null
        val pb = parse(b) ?: return null
        val size = maxOf(pa.size, pb.size, 3)
        for (i in 0 until size) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    fun isNewer(candidate: String, current: String): Boolean = (compare(candidate, current) ?: 0) > 0

    /** "v1.1.0" -> "1.1.0"; falls back to the trimmed string. */
    fun displayVersion(version: String): String =
        parse(version)?.let { parts ->
            val normalized = if (parts.size < 3) parts + List(3 - parts.size) { 0 } else parts
            normalized.joinToString(".")
        } ?: version.trim().removePrefix("v")

    /** Converts simple release-note Markdown into readable plain text for a dialog. */
    fun releaseNotes(markdown: String): String {
        val text = markdown.lines().joinToString("\n") { raw ->
            var line = raw.trim()
            line = HEADING_REGEX.replace(line, "")
            line = LINK_REGEX.replace(line, "$1")
            line = line.replace("**", "").replace("__", "").replace("`", "")
            if (line.startsWith("- ")) "• " + line.removePrefix("- ") else line
        }
        return EXTRA_BLANK_LINES.replace(text, "\n\n").trim()
    }
}
