package org.octopusden.octopus.license.notices.impl.reading

/**
 * What the headers of a library's own code files say, without the files themselves (design,
 * Decision 6).
 *
 * @param codeFiles the code files read, with a header or not.
 * @param withHeader those with at least one statement in their first 40 lines.
 * @param lines each statement to the number of files it heads; the 30 most common only.
 */
internal data class HeaderTally(
    val codeFiles: Int,
    val withHeader: Int,
    val lines: Map<String, Int>,
)
