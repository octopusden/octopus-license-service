package org.octopusden.octopus.license.notices.impl

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.impl.reading.ArchiveContents
import org.octopusden.octopus.license.notices.impl.reading.HeaderTally
import org.octopusden.octopus.license.notices.impl.reading.PackageReading
import org.octopusden.octopus.license.notices.impl.reading.TestArchives.tarGz
import org.octopusden.octopus.license.notices.impl.reading.TestArchives.zip
import org.octopusden.octopus.license.notices.impl.reading.TextFile

/** Design, Decisions 7 and 9: what is opened, in what order, and what a failure keeps. */
internal class PackageReaderTest {
    private val base = "maven-virtual/org/acme/acme-core/1.0/acme-core-1.0"
    private val jar = zip("META-INF/LICENSE" to "Copyright 2020 Acme", "org/acme/A.class" to "")
    private val sourcesJar = zip("org/acme/A.java" to "// Copyright 2020 Acme")
    private val license = ArchiveContents(listOf(TextFile("META-INF/LICENSE", "Copyright 2020 Acme")))
    private val headers = ArchiveContents(emptyList(), HeaderTally(1, 1, mapOf("Copyright 2020 Acme" to 1)))

    private fun read(
        purl: String,
        files: Map<String, ByteArray>,
        failing: Set<String> = emptySet(),
    ): Pair<PackageReading, List<String>> {
        val archives = InMemoryPackageArchives(files, failing)
        val reading = PackageReader(ArchiveLocator(archives, REPOSITORIES), archives).read(PackageId.parse(purl) as PackageId.Purl)
        return reading to archives.opened
    }

    private fun assertFailed(
        expected: PackageReading,
        reading: PackageReading,
    ) {
        val problem = requireNotNull(reading.problem) { "a failed reading should carry its problem" }
        assertEquals(expected, reading.copy(problem = null))
        assertFalse(problem.isBlank())
    }

    @Test
    @DisplayName("maven: the jar is read for its license files, the sources jar for its headers")
    fun maven() {
        val (reading, opened) = read("pkg:maven/org.acme/acme-core@1.0", mapOf("$base.jar" to jar, "$base-sources.jar" to sourcesJar))
        assertEquals(PackageReading(license, headers), reading)
        assertEquals(listOf("$base.jar", "$base-sources.jar"), opened)
    }

    @Test
    @DisplayName("maven: no jar, so the aar")
    fun aar() {
        val (reading, opened) = read("pkg:maven/org.acme/acme-core@1.0", mapOf("$base.aar" to jar))
        assertEquals(PackageReading(license, null), reading)
        assertEquals(listOf("$base.jar", "$base.aar", "$base-sources.jar"), opened)
    }

    @Test
    @DisplayName("maven: neither jar nor aar, so nothing more is read")
    fun mavenMissing() {
        val (reading, opened) = read("pkg:maven/org.acme/acme-core@1.0", emptyMap())
        assertEquals(PackageReading(null, null), reading)
        assertEquals(listOf("$base.jar", "$base.aar"), opened)
    }

    @Test
    @DisplayName("npm: one read gives both the license files and the headers")
    fun npm() {
        val tgz = tarGz("package/LICENSE" to "Copyright 2014 Jon", "package/index.js" to "// Copyright 2014 Jon")
        val path = "api/npm/npm/is-number/-/is-number-7.0.0.tgz"
        val (reading, opened) = read("pkg:npm/is-number@7.0.0", mapOf(path to tgz))
        val contents =
            ArchiveContents(listOf(TextFile("package/LICENSE", "Copyright 2014 Jon")), HeaderTally(1, 1, mapOf("Copyright 2014 Jon" to 1)))
        assertEquals(PackageReading(contents, contents), reading)
        assertEquals(listOf(path), opened)
    }

    @Test
    @DisplayName("a failed jar read still reads the sources; the reading is failed")
    fun jarFails() {
        val (reading, _) =
            read("pkg:maven/org.acme/acme-core@1.0", mapOf("$base-sources.jar" to sourcesJar), failing = setOf("$base.jar"))
        assertFailed(PackageReading(null, headers), reading)
    }

    @Test
    @DisplayName("a failed sources read keeps the jar's license files; the reading is failed")
    fun sourcesFail() {
        val (reading, _) =
            read("pkg:maven/org.acme/acme-core@1.0", mapOf("$base.jar" to jar), failing = setOf("$base-sources.jar"))
        assertFailed(PackageReading(license, null), reading)
    }

    @Test
    @DisplayName("a body that isn't the archive is a failed read")
    fun unreadable() {
        val (reading, _) = read("pkg:maven/org.acme/acme-core@1.0", mapOf("$base.jar" to "<html>502</html>".toByteArray()))
        assertFailed(PackageReading(null, null), reading)
    }

    @Test
    @DisplayName("a failed read's problem names the path and Artifactory's answer")
    fun problemNamesThePath() {
        val (reading, _) = read("pkg:maven/org.acme/acme-core@1.0", mapOf("$base.jar" to jar), failing = setOf("$base-sources.jar"))
        assertEquals("$base-sources.jar: HTTP 500 for $base-sources.jar", reading.problem)
    }

    @Test
    @DisplayName("a failed index read is a failed reading, with nothing read")
    fun locateFails() {
        val (reading, opened) = read("pkg:pub/args@2.7.0", emptyMap(), failing = setOf("api/pub/pub-virtual/api/packages/args"))
        assertFailed(PackageReading(null, null), reading)
        assertEquals(listOf("api/pub/pub-virtual/api/packages/args"), opened)
    }

    @Test
    @DisplayName("a type Artifactory doesn't hold opens nothing and is not failed")
    fun otherType() {
        val (reading, opened) = read("pkg:cocoapods/Alamofire@5.8.0", emptyMap())
        assertEquals(PackageReading(null, null), reading)
        assertEquals(emptyList<String>(), opened)
    }
}
