package org.octopusden.octopus.license.runner.packaging

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.octopusden.octopus.license.core.dto.ReleasedFileSummary

class DmsLicenseNamingTest {
    @ParameterizedTest(name = "{0} -> {2} : {3}")
    @CsvSource(
        "com.example.x:app:zip, MAVEN, app, licenses-zip",
        "com.example.x:app:tar.gz:linux, MAVEN, app, licenses-tar_gz-linux",
        "octopusden/app-server:1.2, DOCKER, app-server, licenses-docker",
    )
    @DisplayName("the proposal's table: the license zip takes the distribution artifact's artifactId, and its extension and classifier")
    fun table(
        entry: String,
        kind: String,
        artifactId: String,
        classifier: String,
    ) {
        assertEquals(DmsName(artifactId, classifier), nameOf(file(entry, kind)))
    }

    @Test
    @DisplayName("a character outside [A-Za-z0-9_-] becomes _, in the artifactId and the classifier")
    fun sanitised() {
        assertEquals(DmsName("my_app", "licenses-zip-dist_1"), nameOf(file("com.x:my.app:zip:dist+1")))
    }

    @Test
    @DisplayName("an image behind a registry host and port is named after its last path segment")
    fun registryHost() {
        assertEquals(DmsName("app", "licenses-docker"), nameOf(file("docker.example.com:5000/team/app:1.2", "DOCKER")))
    }

    @Test
    @DisplayName("an image with no tag is named after its last path segment")
    fun noTag() {
        assertEquals(DmsName("app", "licenses-docker"), nameOf(file("docker.example.com:5000/team/app", "DOCKER")))
    }

    @Test
    @DisplayName("an image with a longer path is named after its last path segment")
    fun longerPath() {
        assertEquals(DmsName("app-server", "licenses-docker"), nameOf(file("octopusden/app/app-server:1.2", "DOCKER")))
    }

    @Test
    @DisplayName("a file share entry and a kind the runner does not know get no name")
    fun noName() {
        val names =
            DmsLicenseNaming.names(
                listOf(
                    file("file:///share/app/Builder-1.0.exe", "FILE_SHARE"),
                    file("com.x:app:zip", "NEW_KIND"),
                ),
                VERSION,
            )

        assertEquals(emptyMap<String, DmsName>(), names)
    }

    @Test
    @DisplayName("an undeclared file gets no name: the portal derives names from the declared files only")
    fun undeclared() {
        assertEquals(null, nameOf(file("com.x:tools:jar", declared = false)))
    }

    @Test
    @DisplayName(
        "an undeclared file with a declared file's name, as another tag of a declared image: the declared file keeps its plain name",
    )
    fun undeclaredDoesNotClash() {
        val names =
            DmsLicenseNaming.names(
                listOf(
                    file("team/app:1", "DOCKER"),
                    file("team/app:2", "DOCKER", declared = false),
                    file("com.b:app:zip", declared = false),
                ),
                VERSION,
            )

        assertEquals(mapOf("team/app:1" to DmsName("app", "licenses-docker")), names)
    }

    @Test
    @DisplayName("same artifactId and classifier from two groups: each gets its group; a file without a clash keeps its plain name")
    fun mavenClash() {
        val names =
            DmsLicenseNaming.names(
                listOf(file("com.a:app:zip"), file("com.b:app:zip"), file("com.a:app:tar.gz")),
                VERSION,
            )

        assertEquals(
            mapOf(
                "com.a:app:zip" to DmsName("app", "licenses-zip-com_a"),
                "com.b:app:zip" to DmsName("app", "licenses-zip-com_b"),
                "com.a:app:tar.gz" to DmsName("app", "licenses-tar_gz"),
            ),
            names,
        )
    }

    @Test
    @DisplayName("same image name from two paths: each gets its path; an image with no path is in library, as on Docker Hub")
    fun imageClash() {
        val names =
            DmsLicenseNaming.names(
                listOf(file("team-a/app:1.2", "DOCKER"), file("registry:5000/team.b/app:1.2", "DOCKER"), file("app:1.2", "DOCKER")),
                VERSION,
            )

        assertEquals(
            mapOf(
                "team-a/app:1.2" to DmsName("app", "licenses-docker-team-a"),
                "registry:5000/team.b/app:1.2" to DmsName("app", "licenses-docker-registry_5000_team_b"),
                "app:1.2" to DmsName("app", "licenses-docker-library"),
            ),
            names,
        )
    }

    @Test
    @DisplayName("the file name is the one DMS gives the uploaded file")
    fun fileName() {
        assertEquals("app-2.4.0-licenses-tar_gz-linux.zip", DmsName("app", "licenses-tar_gz-linux").fileName("2.4.0"))
    }

    @Test
    @DisplayName(
        "groups that differ only in characters DMS does not allow still clash with the group: both get no name, others keep theirs",
    )
    fun clashAfterGroup() {
        val names =
            DmsLicenseNaming.names(
                listOf(file("com.a:app:zip"), file("com_a:app:zip"), file("com.a:other:zip")),
                VERSION,
            )

        assertEquals(mapOf("com.a:other:zip" to DmsName("other", "licenses-zip")), names)
    }

    @Test
    @DisplayName("a name with its group added that equals another file's plain name: both get no name")
    fun groupNameEqualsPlainName() {
        val names =
            DmsLicenseNaming.names(
                listOf(file("com.a:app:zip"), file("com.b:app:zip"), file("x:app:zip:com_a")),
                VERSION,
            )

        assertEquals(mapOf("com.b:app:zip" to DmsName("app", "licenses-zip-com_b")), names)
    }

    @Test
    @DisplayName("a name with its group added that equals another file's plain name, both names unique: that file gets no name")
    fun groupNameEqualsAnotherPlainName() {
        val names =
            DmsLicenseNaming.names(
                listOf(file("com.a:app:zip"), file("com.b:app:zip"), file("x:app:zip:com_a"), file("y:app:zip:com_a")),
                VERSION,
            )

        assertEquals(
            mapOf(
                "com.b:app:zip" to DmsName("app", "licenses-zip-com_b"),
                "x:app:zip:com_a" to DmsName("app", "licenses-zip-com_a-x"),
                "y:app:zip:com_a" to DmsName("app", "licenses-zip-com_a-y"),
            ),
            names,
        )
    }

    private fun nameOf(file: ReleasedFileSummary) = DmsLicenseNaming.names(listOf(file), VERSION)[file.entry]

    private fun file(
        entry: String,
        kind: String = "MAVEN",
        declared: Boolean = true,
    ) = ReleasedFileSummary(entry, kind, declared, null)

    private companion object {
        const val VERSION = "2.4.0"
    }
}
