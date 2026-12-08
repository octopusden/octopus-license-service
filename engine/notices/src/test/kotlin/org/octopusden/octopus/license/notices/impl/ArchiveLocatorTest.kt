package org.octopusden.octopus.license.notices.impl

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.impl.reading.ArchiveFormat
import org.octopusden.octopus.license.notices.model.PackageRepositories
import java.io.IOException

/** Expected paths are the prototype's `locate` answers, written root-relative (design, Decision 7). */
internal class ArchiveLocatorTest {
    private fun locate(
        purl: String,
        files: Map<String, String> = emptyMap(),
        failing: Set<String> = emptySet(),
        repositories: PackageRepositories = REPOSITORIES,
    ) = ArchiveLocator(InMemoryPackageArchives(files.mapValues { it.value.toByteArray() }, failing), repositories)
        .locate(PackageId.parse(purl) as PackageId.Purl)

    @Test
    @DisplayName("each type is read from its configured repository")
    fun configuredRepositories() {
        val custom = PackageRepositories("m2", "npm-remote", "go-remote", "pypi-remote", "pub-remote")
        val pypiIndex = """<a href="../../packages/aa/six-1.16.0-py2.py3-none-any.whl">x</a>"""
        val pubJson = """{"versions":[{"archive_url":"https://host/artifactory/api/pub/pub-remote/packages/path/versions/1.3.0.tar.gz"}]}"""
        val files = mapOf("api/pypi/pypi-remote/simple/six/" to pypiIndex, "api/pub/pub-remote/api/packages/path" to pubJson)
        assertEquals(
            listOf(
                "m2/junit/junit/4.13/junit-4.13.jar",
                "api/npm/npm-remote/is-number/-/is-number-7.0.0.tgz",
                "api/go/go-remote/github.com/pkg/errors/@v/v0.9.1.zip",
                "api/pypi/pypi-remote/packages/aa/six-1.16.0-py2.py3-none-any.whl",
                "api/pub/pub-remote/packages/path/versions/1.3.0.tar.gz",
            ),
            listOf(
                "pkg:maven/junit/junit@4.13",
                "pkg:npm/is-number@7.0.0",
                "pkg:golang/github.com/pkg/errors@v0.9.1",
                "pkg:pypi/six@1.16.0",
                "pkg:pub/path@1.3.0",
            ).map { locate(it, files, repositories = custom)?.pkg?.first()?.path },
        )
    }

    @Test
    @DisplayName("maven: the jar, else the aar, and the sources jar beside them; nothing is opened to locate")
    fun maven() {
        val base = "maven-virtual/org/springframework/spring-core/6.1.3/spring-core-6.1.3"
        assertEquals(
            Located(
                listOf(ArchivePath("$base.jar", ArchiveFormat.ZIP), ArchivePath("$base.aar", ArchiveFormat.ZIP)),
                ArchivePath("$base-sources.jar", ArchiveFormat.ZIP),
            ),
            locate("pkg:maven/org.springframework/spring-core@6.1.3"),
        )
    }

    @Test
    @DisplayName("npm: the tarball under the full name, named after its last segment, scoped or not")
    fun npm() {
        assertEquals(
            Located(listOf(ArchivePath("api/npm/npm/is-number/-/is-number-7.0.0.tgz", ArchiveFormat.TAR_GZ))),
            locate("pkg:npm/is-number@7.0.0"),
        )
        assertEquals(
            Located(listOf(ArchivePath("api/npm/npm/@babel/core/-/core-7.24.0.tgz", ArchiveFormat.TAR_GZ))),
            locate("pkg:npm/%40babel/core@7.24.0"),
        )
    }

    @Test
    @DisplayName("golang: capitals escaped as ! and lower case, in module and version; v added when missing")
    fun golang() {
        assertEquals(
            Located(listOf(ArchivePath("api/go/go-virtual/github.com/!azure/go-ntlmssp/@v/v0.1.1.zip", ArchiveFormat.ZIP))),
            locate("pkg:golang/github.com/Azure/go-ntlmssp@0.1.1"),
        )
        assertEquals(
            Located(listOf(ArchivePath("api/go/go-virtual/example.com/m/@v/v1.0.0-!r!c1.zip", ArchiveFormat.ZIP))),
            locate("pkg:golang/example.com/m@v1.0.0-RC1"),
        )
    }

    @Test
    @DisplayName("pypi: the project normalised; the wheel before the sdist; the href resolved against the index")
    fun pypiWheel() {
        val index =
            """
            <a href="../../packages/packages/aa/python_dateutil-2.8.2.tar.gz#sha256=1">python_dateutil-2.8.2.tar.gz</a>
            <a href="../../packages/packages/bb/python_dateutil-2.8.2-py2.py3-none-any.whl#sha256=2">whl</a>
            <a href="../../packages/packages/cc/python_dateutil-2.8.20-py3-none-any.whl#sha256=3">other version</a>
            """.trimIndent()
        assertEquals(
            Located(
                listOf(
                    ArchivePath(
                        "api/pypi/pypi/packages/packages/bb/python_dateutil-2.8.2-py2.py3-none-any.whl",
                        ArchiveFormat.ZIP,
                    ),
                ),
            ),
            locate("pkg:pypi/python-dateutil@2.8.2", mapOf("api/pypi/pypi/simple/python-dateutil/" to index)),
        )
    }

    @Test
    @DisplayName("pypi: a name with a hyphen matches its underscored file name, which the prototype missed")
    fun pypiHyphen() {
        val index = """<a href="../../packages/packages/dd/dbus_python-1.2.18.tar.gz#sha256=4">x</a>"""
        assertEquals(
            Located(listOf(ArchivePath("api/pypi/pypi/packages/packages/dd/dbus_python-1.2.18.tar.gz", ArchiveFormat.TAR_GZ))),
            locate("pkg:pypi/dbus-python@1.2.18", mapOf("api/pypi/pypi/simple/dbus-python/" to index)),
        )
    }

    @Test
    @DisplayName("pypi: Some.Project_Name is listed as some-project-name; a sdist zip is a zip")
    fun pypiNormalised() {
        val index = """<a href="../../packages/packages/ee/Some.Project_Name-1.0.zip">x</a>"""
        assertEquals(
            Located(listOf(ArchivePath("api/pypi/pypi/packages/packages/ee/Some.Project_Name-1.0.zip", ArchiveFormat.ZIP))),
            locate("pkg:pypi/Some.Project_Name@1.0", mapOf("api/pypi/pypi/simple/some-project-name/" to index)),
        )
    }

    @Test
    @DisplayName("pypi: a dotted name matches its files with the dot normalised to an underscore")
    fun pypiDotted() {
        val index = """<a href="../../packages/packages/ff/zope_interface-7.0-py3-none-any.whl">x</a>"""
        assertEquals(
            Located(listOf(ArchivePath("api/pypi/pypi/packages/packages/ff/zope_interface-7.0-py3-none-any.whl", ArchiveFormat.ZIP))),
            locate("pkg:pypi/zope.interface@7.0", mapOf("api/pypi/pypi/simple/zope-interface/" to index)),
        )
    }

    @Test
    @DisplayName("pypi: no index, or the version not in it, is not found")
    fun pypiMissing() {
        assertNull(locate("pkg:pypi/requests@2.0.0"))
        assertNull(
            locate(
                "pkg:pypi/requests@2.0.0",
                mapOf("api/pypi/pypi/simple/requests/" to """<a href="../../packages/requests-2.0.1.tar.gz">x</a>"""),
            ),
        )
    }

    @Test
    @DisplayName("pub: the path of the version's archive_url, from the Artifactory API on; another version is not found")
    fun pub() {
        val json =
            """
            {"name":"args","versions":[
             {"version":"2.6.0","archive_url":"https://artifactory.example.com/artifactory/api/pub/pub-virtual/packages/args/versions/2.6.0.tar.gz","pubspec":{"version":"2.6.0"}},
             {"version":"2.7.0","archive_url":"https://artifactory.example.com/artifactory/api/pub/pub-virtual/packages/args/versions/2.7.0.tar.gz","pubspec":{"version":"2.7.0"}}
            ]}
            """.trimIndent()
        val files = mapOf("api/pub/pub-virtual/api/packages/args" to json)
        assertEquals(
            Located(listOf(ArchivePath("api/pub/pub-virtual/packages/args/versions/2.7.0.tar.gz", ArchiveFormat.TAR_GZ))),
            locate("pkg:pub/args@2.7.0", files),
        )
        assertNull(locate("pkg:pub/args@9.9.9", files))
        assertNull(locate("pkg:pub/args@2.7.0"))
    }

    @Test
    @DisplayName("a link's escapes are decoded, as every path given to the archives is")
    fun linkDecoded() {
        val json =
            """{"versions":[{"version":"1.0.0+1","archive_url":"https://a.example.com/artifactory/api/pub/pub-virtual/packages/x/versions/1.0.0%2B1.tar.gz"}]}"""
        assertEquals(
            Located(listOf(ArchivePath("api/pub/pub-virtual/packages/x/versions/1.0.0+1.tar.gz", ArchiveFormat.TAR_GZ))),
            locate("pkg:pub/x@1.0.0%2B1", mapOf("api/pub/pub-virtual/api/packages/x" to json)),
        )
    }

    @Test
    @DisplayName("an archive_url or href off the Artifactory API is never followed")
    fun neverAnotherHost() {
        val json = """{"versions":[{"version":"1.0.0","archive_url":"https://evil.example.com/x/1.0.0.tar.gz"}]}"""
        assertNull(locate("pkg:pub/x@1.0.0", mapOf("api/pub/pub-virtual/api/packages/x" to json)))
        val index = """<a href="https://evil.example.com/x-1.0.tar.gz">x</a>"""
        assertNull(locate("pkg:pypi/x@1.0", mapOf("api/pypi/pypi/simple/x/" to index)))
    }

    @Test
    @DisplayName("another package type is not located")
    fun otherType() {
        assertNull(locate("pkg:cocoapods/Alamofire@5.8.0"))
        assertNull(locate("pkg:conan/zlib@1.3"))
    }

    @Test
    @DisplayName("purl name and version are URL-decoded")
    fun decoded() {
        assertEquals(
            Located(listOf(ArchivePath("api/npm/npm/@scope/a b/-/a b-1.0.0+build.tgz", ArchiveFormat.TAR_GZ))),
            locate("pkg:npm/%40scope/a%20b@1.0.0%2Bbuild"),
        )
    }

    @Test
    @DisplayName("a failed index read is a failure, not a missing package")
    fun indexFails() {
        assertThrows<IOException> {
            locate("pkg:pub/args@2.7.0", failing = setOf("api/pub/pub-virtual/api/packages/args"))
        }
    }
}
