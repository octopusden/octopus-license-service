package org.octopusden.octopus.license.notices.model

/**
 * What one library version's own package says about its copyright: its holders and its `NOTICE`
 * files, or, when it names no holder, why (design, Decision 5).
 *
 * @param holders the license files' copyright lines first, then those [addedFromHeaders]; empty
 * for a label.
 * @param addedFromHeaders the holders the source headers added to the license files' (Decision 3).
 * @param noticeFiles the library's own `NOTICE` files, for every outcome; whether they ship is the
 * license policy's answer, not this one's.
 * @param packageRead whether the package itself, which holds the license and `NOTICE` files, was read.
 * Apart from [outcome]: a Maven jar can fail while its `-sources.jar` names a holder. Without it, an empty
 * [noticeFiles] proves nothing.
 */
data class CopyrightNotice(
    val outcome: NoticeOutcome,
    val holders: List<String>,
    val addedFromHeaders: List<String> = emptyList(),
    val noticeFiles: List<NoticeFile> = emptyList(),
    val packageRead: Boolean = true,
)

/** Where the holders came from, or, for the last three, a label: nothing further is looked up. */
enum class NoticeOutcome {
    /** The library's own `LICENSE`, `NOTICE`, `COPYING` or `COPYRIGHT` files name a holder. */
    LICENSE_FILES,

    /** Its license files name none; the headers of its own code files do. */
    SOURCE_HEADERS,

    /** Its code was read and names no holder, nor do its license files. */
    NONE_IN_SOURCES,

    /** Its package was read, but it has no code to read; its license files name no holder. */
    NO_SOURCES,

    /** Its package was not found, or a read failed, and what was read names no holder. */
    UNKNOWN,
}

/** @param path the file's path inside the package, as the archive names it. */
data class NoticeFile(
    val path: String,
    val text: String,
)
