package org.octopusden.octopus.license.evaluation.impl

import org.octopusden.octopus.license.inventory.model.Evidence
import org.octopusden.octopus.license.inventory.model.FileKind
import org.octopusden.octopus.license.inventory.model.FoundLibrary
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.inventory.model.ReleasedFile

internal enum class Scope {
    COUNTED,

    /** Comes with the operating system of an image; skipped and counted. */
    OS_PACKAGE,

    /**
     * Xray cannot tell base-image Python (yum, subscription-manager) from an application's, so Python
     * the image scan alone found in images is set aside; Python the build itself declared is counted.
     */
    BASE_IMAGE_PYTHON,

    /** Not a package; counted nowhere. */
    IMAGE_LAYER,
}

/**
 * Whether a library counts, in the prototype's order (D3). Knows the released files to tell an
 * image apart, and the other libraries to tell which files hold a JDK operating-system package.
 */
internal class PackageScope(
    releasedFiles: List<ReleasedFile>,
    libraries: List<FoundLibrary>,
) {
    private val images = releasedFiles.filter { it.kind == FileKind.DOCKER }.map { it.entry }.toSet()
    private val filesWithJdkPackage =
        libraries.filter { it.isJdkOsPackage() }.flatMap { it.foundIn }.toSet()

    fun of(library: FoundLibrary) =
        when (val id = library.id) {
            is PackageId.ChecksumOnly if id.isImageLayer -> Scope.IMAGE_LAYER
            // Evidence per released file, not "only in images": a solution packs its images in a tgz. Per layer: TD-005.
            is PackageId.ChecksumOnly if id.fileName in JDK_FILE_NAMES &&
                library.foundIn.isNotEmpty() &&
                library.foundIn.all { it in filesWithJdkPackage } -> Scope.OS_PACKAGE
            else -> byType(library)
        }

    /**
     * Read from the rendered purl, not [PackageId.Purl]: a purl without a version is valid and parses as unrecognized.
     * The name's vendor (`amazon/java-17-amazon-corretto-headless`) is not part of the package.
     */
    private fun FoundLibrary.isJdkOsPackage() =
        id.type in OS_PACKAGE_TYPES &&
            isJavaName(
                id
                    .toString()
                    .substringBefore('?')
                    .substringBefore('#')
                    .substringBefore('@')
                    .substringAfterLast('/'),
            )

    /**
     * A JRE-only package names no JDK: `temurin-17-jre`, `default-jre-headless`, `java-17-amazon-corretto-headless`.
     * `java-` counts only before a version: `java-common` holds no runtime.
     */
    private fun isJavaName(packageName: String) =
        packageName.lowercase().let { name ->
            JDK in name || JAVA_WITH_VERSION.containsMatchIn(name) || JRE in name.split(NON_ALPHANUMERIC)
        }

    private fun byType(library: FoundLibrary) =
        when (library.id.type) {
            DOCKER -> Scope.IMAGE_LAYER
            in OS_PACKAGE_TYPES -> Scope.OS_PACKAGE
            PYPI if library.evidence == ONLY_BINARY_SCAN && library.foundIn.isNotEmpty() && library.foundIn.all { it in images } ->
                Scope.BASE_IMAGE_PYTHON
            else -> Scope.COUNTED
        }

    private companion object {
        const val DOCKER = "docker"
        const val PYPI = "pypi"
        val OS_PACKAGE_TYPES = setOf("rpm", "deb", "alpine")
        val ONLY_BINARY_SCAN = setOf(Evidence.BINARY_SCAN)
        const val JDK = "jdk"
        const val JRE = "jre"
        val JAVA_WITH_VERSION = Regex("^java-[0-9]")
        val NON_ALPHANUMERIC = Regex("[^a-z0-9]+")

        /**
         * The files of a JDK's own installation that Xray reports by checksum. Not `javafx-swt.jar`:
         * JavaFX is no part of a JDK package.
         */
        val JDK_FILE_NAMES =
            setOf(
                "jrt-fs.jar",
                "rt.jar",
                "tools.jar",
                "charsets.jar",
                "cldrdata.jar",
                "dnsns.jar",
                "dt.jar",
                "jaccess.jar",
                "jce.jar",
                "jconsole.jar",
                "jfr.jar",
                "jsse.jar",
                "local_policy.jar",
                "US_export_policy.jar",
                "localedata.jar",
                "management-agent.jar",
                "nashorn.jar",
                "resources.jar",
                "sa-jdi.jar",
                "sunec.jar",
                "sunjce_provider.jar",
                "sunpkcs11.jar",
                "zipfs.jar",
            )
    }
}
