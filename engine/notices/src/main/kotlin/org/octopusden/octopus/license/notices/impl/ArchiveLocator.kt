package org.octopusden.octopus.license.notices.impl

import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.impl.port.PackageArchives
import org.octopusden.octopus.license.notices.impl.reading.ArchiveFormat
import org.octopusden.octopus.license.notices.model.PackageRepositories

/** An archive by its path from the Artifactory root URL. */
internal data class ArchivePath(
    val path: String,
    val format: ArchiveFormat,
)

/**
 * Where a library version is read from.
 *
 * @param pkg the package's possible paths, the first that exists wins: a Maven library is a jar, else an aar.
 * @param sources the archive of its source code when that is another one (a Maven `-sources.jar`); null when
 * the package is its own source.
 */
internal data class Located(
    val pkg: List<ArchivePath>,
    val sources: ArchivePath? = null,
)

/**
 * Where each package type lives in Artifactory, in its configured repository (design, Decision 7). PyPI and
 * pub list their files in an index, read here; every other path is built from the purl alone. Never answers
 * a path off the Artifactory API, so the token can't be sent elsewhere by an index's link.
 */
internal class ArchiveLocator(
    private val archives: PackageArchives,
    private val repositories: PackageRepositories,
) {
    private val pypiApi = "api/pypi/${repositories.pypi}/"
    private val pubApi = "api/pub/${repositories.pub}/"

    /**
     * Null when Artifactory doesn't hold the type, or its index doesn't list the version.
     *
     * @throws java.io.IOException when an index can't be read.
     */
    fun locate(purl: PackageId.Purl): Located? {
        val name = PercentDecoding.decode(purl.name)
        val version = PercentDecoding.decode(purl.version)
        return when (purl.type) {
            PackageId.MAVEN -> maven(name, version)
            "npm" -> npm(name, version)
            "golang" -> golang(name, version)
            "pypi" -> pypi(name, version)
            "pub" -> pub(name, version)
            else -> null
        }
    }

    private fun maven(
        name: String,
        version: String,
    ): Located {
        val group = name.substringBefore('/')
        val artifact = name.substringAfter('/')
        val base = "${repositories.maven}/${group.replace('.', '/')}/$artifact/$version/$artifact-$version"
        return Located(
            listOf(ArchivePath("$base.jar", ArchiveFormat.ZIP), ArchivePath("$base.aar", ArchiveFormat.ZIP)),
            ArchivePath("$base-sources.jar", ArchiveFormat.ZIP),
        )
    }

    private fun npm(
        name: String,
        version: String,
    ): Located {
        val tarball = "${name.substringAfterLast('/')}-$version.tgz"
        return Located(listOf(ArchivePath("api/npm/${repositories.npm}/$name/-/$tarball", ArchiveFormat.TAR_GZ)))
    }

    private fun golang(
        module: String,
        version: String,
    ): Located {
        val tagged = if (version.startsWith("v")) version else "v$version"
        val path = "api/go/${repositories.golang}/${goEscape(module)}/@v/${goEscape(tagged)}.zip"
        return Located(listOf(ArchivePath(path, ArchiveFormat.ZIP)))
    }

    private fun pypi(
        name: String,
        version: String,
    ): Located? {
        val index = pypiApi + "simple/${name.replace(PYPI_SEPARATORS, "-").lowercase()}/"
        val page = text(index) ?: return null
        val stem = name.split(PYPI_SEPARATORS).joinToString("[-_.]+") { Regex.escape(it) }
        val file = Regex("/$stem-${Regex.escape(version)}(-|\\.tar\\.gz|\\.zip)", RegexOption.IGNORE_CASE)
        return HREF
            .findAll(page)
            .map { it.groupValues[1] }
            .filter { file.containsMatchIn(it) }
            .mapNotNull { href -> rootRelative(href, index, pypiApi)?.let { path -> format(path)?.let { ArchivePath(path, it) } } }
            .sortedBy { !it.path.endsWith(".whl") }
            .firstOrNull()
            ?.let { Located(listOf(it)) }
    }

    private fun pub(
        name: String,
        version: String,
    ): Located? {
        val json = text("${pubApi}api/packages/$name") ?: return null
        // The version's archive_url, by its Artifactory form `…/versions/<version>.tar.gz`, so no JSON parser is needed.
        return ARCHIVE_URL
            .findAll(json)
            .map { it.groupValues[1] }
            .firstOrNull { PercentDecoding.decode(it).endsWith("/versions/$version.tar.gz") }
            ?.let { rootRelative(it, pubApi, pubApi) }
            ?.let { Located(listOf(ArchivePath(it, ArchiveFormat.TAR_GZ))) }
    }

    private fun text(path: String) = archives.open(path)?.use { String(it.readBytes(), Charsets.UTF_8) }

    private companion object {
        val PYPI_SEPARATORS = Regex("[-_.]+")
        val HREF = Regex("""href="([^"#]+)""")
        val ARCHIVE_URL = Regex(""""archive_url"\s*:\s*"([^"]+)"""")
        val CAPITAL = Regex("[A-Z]")

        // Go's module proxy protocol: a capital is `!` and its lower case, so paths survive case-insensitive file systems.
        fun goEscape(path: String) = path.replace(CAPITAL) { "!" + it.value.lowercase() }

        fun format(path: String) =
            when {
                path.endsWith(".whl") || path.endsWith(".zip") -> ArchiveFormat.ZIP
                path.endsWith(".tar.gz") -> ArchiveFormat.TAR_GZ
                else -> null
            }

        /**
         * [ref] as a decoded path from the Artifactory root, as [PackageArchives] takes it: a relative link
         * is resolved against [base]; an absolute one keeps its part from [api] on. Null when it leads
         * anywhere but [api].
         */
        fun rootRelative(
            ref: String,
            base: String,
            api: String,
        ): String? {
            val bare = ref.substringBefore('#').substringBefore('?')
            if ("://" in bare || bare.startsWith("/")) {
                val at = bare.indexOf("/$api")
                return if (at < 0) null else PercentDecoding.decode(bare.substring(at + 1))
            }
            val segments = base.split('/').dropLast(1).toMutableList()
            bare.split('/').forEach { segment ->
                when (segment) {
                    ".." -> segments.removeLastOrNull()
                    "." -> Unit
                    else -> segments += segment
                }
            }
            return segments.joinToString("/").takeIf { it.startsWith(api) }?.let(PercentDecoding::decode)
        }
    }
}

/** `%XX` sequences as UTF-8, as a purl encodes its name and version; `+` stays a plus, unlike form decoding. */
internal object PercentDecoding {
    private val ESCAPES = Regex("(%[0-9A-Fa-f]{2})+")

    fun decode(text: String): String =
        text.replace(ESCAPES) { run ->
            val bytes = run.value
                .chunked(3)
                .map { it.substring(1).toInt(16).toByte() }
                .toByteArray()
            String(bytes, Charsets.UTF_8)
        }
}
