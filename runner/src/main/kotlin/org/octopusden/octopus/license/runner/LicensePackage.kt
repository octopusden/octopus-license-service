package org.octopusden.octopus.license.runner

import org.octopusden.octopus.license.core.dto.ReleasedFileSummary
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * One released file's license files, zipped on their own.
 *
 * @param entry the released file it is for; null for a folder the summary does not list.
 * @param dmsName its `compliance-artifacts` name; null when it has none, as for a file share.
 */
internal class InnerZip(
    val name: String,
    val entry: String?,
    val dmsName: DmsName?,
    val bytes: ByteArray,
)

internal class PackagedLicenses(
    val zip: ByteArray,
    val innerZips: List<InnerZip>,
)

/**
 * Turns the service's zip, one folder per released file, into one zip per released file so each
 * can be published on its own (publish design, D1). The HTML leads the outer zip and is in no inner
 * zip: it holds the generation time, and an inner zip must stay byte-identical for the same files
 * (D5).
 */
internal object LicensePackage {
    const val HTML_FILE = "license-report.html"
    private const val LICENSES_XML = "licenses.xml"

    // DOS time, written without a zone: the same bytes on every agent, whatever its time zone.
    private val FIXED_TIME = LocalDateTime.of(2000, 1, 1, 0, 0)

    fun build(
        serviceZip: ByteArray,
        version: String,
        releasedFiles: List<ReleasedFileSummary>,
        html: ByteArray,
    ): PackagedLicenses {
        val (topLevel, folders) = read(serviceZip)
        val names = DmsLicenseNaming.names(releasedFiles)
        val entryOf = releasedFiles.mapNotNull { file -> file.folder?.let { it to file.entry } }.toMap()
        val innerZips =
            folders.map { (folder, files) ->
                val entry = entryOf[folder]
                val dmsName = entry?.let(names::get)
                InnerZip(dmsName?.fileName(version) ?: "$folder.zip", entry, dmsName, zip(files))
            }
        val outer = listOf(HTML_FILE to html) + topLevel + innerZips.map { it.name to it.bytes }
        return PackagedLicenses(zip(outer), innerZips)
    }

    /** Each folder's `licenses.xml`, by folder, in the service's order. */
    fun licensesXml(serviceZip: ByteArray): List<Pair<String, ByteArray>> =
        read(serviceZip).second.mapNotNull { (folder, files) ->
            files.firstOrNull { it.first == LICENSES_XML }?.let { folder to it.second }
        }

    private fun read(serviceZip: ByteArray): Pair<List<Pair<String, ByteArray>>, Map<String, List<Pair<String, ByteArray>>>> {
        val topLevel = mutableListOf<Pair<String, ByteArray>>()
        val folders = linkedMapOf<String, MutableList<Pair<String, ByteArray>>>()
        ZipInputStream(ByteArrayInputStream(serviceZip)).use { input ->
            generateSequence { input.nextEntry }
                .filterNot { it.isDirectory }
                .forEach { entry ->
                    val name = safe(entry.name)
                    val content = input.readAllBytes()
                    if ('/' in name) {
                        folders.getOrPut(name.substringBefore('/')) { mutableListOf() } += name.substringAfter('/') to content
                    } else {
                        topLevel += name to content
                    }
                }
        }
        return topLevel to folders
    }

    private fun safe(name: String): String {
        val segments = name.replace('\\', '/').split('/')
        require(!name.startsWith('/') && !name.startsWith('\\') && ".." !in segments) { "Zip entry leaves the zip: $name" }
        return name
    }

    private fun zip(files: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name).apply { timeLocal = FIXED_TIME })
                zip.write(content)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
