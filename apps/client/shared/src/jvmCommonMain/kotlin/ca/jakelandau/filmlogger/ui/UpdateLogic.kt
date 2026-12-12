package ca.jakelandau.filmlogger.ui

/** Pure release-version comparison for the updater. */
object UpdateLogic {
    /** Semantic-version comparison: a stable release outranks its prereleases. */
    fun isNewer(remote: String, current: String): Boolean = compare(remote, current) > 0

    /** Compare two versions, returning a positive value when [a] is newer. */
    internal fun compare(a: String, b: String): Int {
        val left = parse(a)
        val right = parse(b)
        val core = compareCore(left.core, right.core)
        if (core != 0) return core
        return when {
            left.prerelease.isEmpty() && right.prerelease.isEmpty() -> 0
            left.prerelease.isEmpty() -> 1
            right.prerelease.isEmpty() -> -1
            else -> comparePrerelease(left.prerelease, right.prerelease)
        }
    }

    private data class ParsedVersion(
        val core: List<Int>,
        val prerelease: List<String>,
    )

    private fun parse(version: String): ParsedVersion {
        // Build metadata never participates in precedence.
        val withoutBuild = version.removePrefix("v").substringBefore('+')
        val core = withoutBuild.substringBefore('-')
        val prerelease = withoutBuild
            .substringAfter('-', "")
            .takeIf { it.isNotEmpty() }
            ?.split('.')
            .orEmpty()
        return ParsedVersion(
            core = core.split('.').map { it.toIntOrNull() ?: 0 },
            prerelease = prerelease,
        )
    }

    private fun compareCore(left: List<Int>, right: List<Int>): Int {
        for (index in 0 until maxOf(left.size, right.size)) {
            val difference = left.getOrElse(index) { 0 } - right.getOrElse(index) { 0 }
            if (difference != 0) return difference
        }
        return 0
    }

    private fun comparePrerelease(left: List<String>, right: List<String>): Int {
        for (index in 0 until minOf(left.size, right.size)) {
            val a = left[index]
            val b = right[index]
            val aNumber = a.toIntOrNull()
            val bNumber = b.toIntOrNull()
            val difference = when {
                aNumber != null && bNumber != null -> aNumber.compareTo(bNumber)
                // Numeric identifiers have lower precedence than alphanumeric ones.
                aNumber != null -> -1
                bNumber != null -> 1
                else -> a.compareTo(b)
            }
            if (difference != 0) return difference
        }
        return left.size.compareTo(right.size)
    }
}
