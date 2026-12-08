package org.octopusden.octopus.license.files.impl

import org.octopusden.octopus.license.files.model.MissingText
import org.octopusden.octopus.license.files.model.MissingTextReason
import org.octopusden.octopus.license.files.model.NamedFile
import org.octopusden.octopus.license.policy.model.LicensePolicy
import org.octopusden.octopus.license.policy.model.LicenseText

/**
 * The text file of each license a folder uses, and the ones that cannot be written (D6). A license with
 * holders gets them in its text, or in its copyright file beside it when the text can't hold them; every other
 * registry text loses its placeholder line (design, Decision 16).
 */
internal object LicenseTextFiles {
    private const val DEFAULT_EXTENSION = ".txt"
    private const val COPYRIGHT_FILE = "copyright.txt"

    // The plugin keeps a file's extension only when it is at least two characters long.
    private const val SHORTEST_EXTENSION = 2

    /** @param blocks license to its holders block, for the licenses whose holders ship. */
    fun texts(
        licenses: Set<String>,
        policy: LicensePolicy,
        downloaded: Map<String, ByteArray>,
        blocks: Map<String, String> = emptyMap(),
    ): FolderTexts {
        val files = linkedMapOf<String, ByteArray>()
        val missing = mutableListOf<MissingText>()
        val names = linkedMapOf<String, String>()
        licenses.sorted().forEach { license ->
            val block = blocks[license]
            var held = false
            when (val text = policy.text(license)) {
                is LicenseText.InRegistry -> {
                    val filled = block?.let { CopyrightPlaceholder.fill(text.content, it, isHtml(text.path)) }
                    held = filled != null
                    val content = filled ?: CopyrightPlaceholder.strip(text.content)
                    names[license] = files.addText(fileName(license, text.path), content.toByteArray())
                }
                is LicenseText.AtUrl ->
                    downloaded[text.url]?.let { names[license] = files.addText(fileName(license, text.url), it) }
                        ?: run { missing += MissingText(license, MissingTextReason.DOWNLOAD_FAILED, text.url) }
                null -> missing += MissingText(license, MissingTextReason.NO_REGISTRY_ENTRY)
            }
            if (block != null && !held) files.addText(fileName(license, COPYRIGHT_FILE), "$block\n".toByteArray())
        }
        return FolderTexts(files.map { (name, content) -> NamedFile(name, content) }.sortedBy { it.name }, missing, names)
    }

    private fun isHtml(path: String) = path.lowercase().let { it.endsWith(".html") || it.endsWith(".htm") }

    // Two licenses can get one file name (`Foo/Bar` and `Foo_Bar`): the same text is written once,
    // a different one under the first free `-2`, `-3`, so the zip never holds a name twice.
    private fun MutableMap<String, ByteArray>.addText(
        name: String,
        content: ByteArray,
    ): String {
        val free =
            generateSequence(1) { it + 1 }
                .map { if (it == 1) name else numbered(name, it) }
                .first { candidate -> this[candidate]?.contentEquals(content) != false }
        this[free] = content
        return free
    }

    private fun numbered(
        name: String,
        n: Int,
    ): String {
        val dot = name.lastIndexOf('.')
        return if (dot == -1) "$name-$n" else "${name.substring(0, dot)}-$n${name.substring(dot)}"
    }

    /** The plugin's `getLicenseFileName`, for a license not organized by dependency. */
    fun fileName(
        license: String,
        location: String,
    ): String {
        val name = "${license.replace('/', '_')} - ${lastSegment(location)}"
        val extension = name.lastIndexOf('.')
        val withExtension =
            if (extension == -1 || extension > name.length - SHORTEST_EXTENSION - 1) name + DEFAULT_EXTENSION else name
        return withExtension.lowercase()
    }

    // As the plugin reads a URL: Bitbucket's raw suffix and encoded slashes removed, then the path only.
    private fun lastSegment(location: String): String {
        val path =
            if (location.startsWith("http")) {
                location
                    .replace("/raw?ref=master", "")
                    .replace("%2F", "/")
                    .substringAfter("://")
                    .substringBefore('?')
                    .substringBefore('#')
                    .substringAfter('/', "")
            } else {
                location
            }
        return path.trimEnd('/').substringAfterLast('/')
    }
}

/** @param names license to the name of its text file in the folder; none for a text the folder doesn't hold. */
internal class FolderTexts(
    val files: List<NamedFile>,
    val missing: List<MissingText>,
    val names: Map<String, String> = emptyMap(),
)
