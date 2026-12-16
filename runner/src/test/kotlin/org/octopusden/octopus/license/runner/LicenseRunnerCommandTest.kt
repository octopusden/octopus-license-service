package org.octopusden.octopus.license.runner

import com.github.ajalt.clikt.testing.test
import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.net.InetSocketAddress
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class LicenseRunnerCommandTest {
    @TempDir
    private lateinit var workDir: Path

    private val server = HttpServer.create(InetSocketAddress("localhost", 0), 0).apply { start() }

    @AfterEach
    fun stopServer() = server.stop(0)

    @Test
    @DisplayName("a run that gets no report removes the previous run's report and zip, so they are not published again")
    fun previousOutputIsRemoved() {
        val outputDir = Files.createDirectories(workDir.resolve("license-report"))
        val oldReport = Files.writeString(outputDir.resolve("license-report.json"), "{}")
        val oldZip = Files.write(outputDir.resolve("other-component-0.9-licenses.zip"), byteArrayOf(1))
        val oldHtml = Files.writeString(outputDir.resolve("license-report.html"), "<html/>")
        val oldDms = Files.createDirectories(outputDir.resolve("dms"))
        Files.writeString(oldDms.resolve("acme-server-1.2.3-licenses-zip.zip"), "old")

        val result = LicenseRunnerCommand().test(args(url = UNREACHABLE_URL, outputDir = outputDir))

        assertEquals(0, result.statusCode)
        assertFalse(Files.exists(oldReport))
        assertFalse(Files.exists(oldZip))
        assertFalse(Files.exists(oldHtml))
        assertFalse(Files.exists(oldDms))
        assertTrue(result.stdout.contains("WARNING: License service unavailable"), result.stdout)
    }

    @Test
    @DisplayName("a DONE report without a summary is a warning, not a failed step")
    fun doneWithoutSummaryIsWarning() {
        serveDoneReportWithoutSummary()

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = workDir.resolve("out")))

        assertEquals(0, result.statusCode, result.stderr)
        assertTrue(result.stdout.contains("WARNING: License report for $COMPONENT:$VERSION"), result.stdout)
    }

    @Test
    @DisplayName("an output directory that cannot be written is a warning, not a failed step")
    fun unwritableOutputIsWarning() {
        serveDoneReportWithoutSummary()
        val notADirectory = Files.writeString(workDir.resolve("a-file"), "")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = notADirectory))

        assertEquals(0, result.statusCode, result.stderr)
        assertTrue(result.stdout.contains("WARNING: License runner failed"), result.stdout)
    }

    @Test
    @DisplayName("--check-only writes the report but no license files")
    fun checkOnlyWritesNoZip() {
        serveDoneReportWithoutSummary()
        val outputDir = workDir.resolve("out")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = outputDir) + "--check-only")

        assertEquals(0, result.statusCode, result.stderr)
        assertTrue(Files.exists(outputDir.resolve("license-report.json")))
        assertFalse(Files.exists(outputDir.resolve("$COMPONENT-$VERSION-licenses.zip")))
    }

    @Test
    @DisplayName("--timeout and --poll-interval take the short form, such as 45m")
    fun shortDurationsAreAccepted() {
        serveDoneReportWithoutSummary()

        val result = LicenseRunnerCommand().test(
            listOf(
                "--url",
                serverUrl(),
                "--component",
                COMPONENT,
                "--version",
                VERSION,
                "--output-dir",
                workDir.resolve("out").toString(),
                "--timeout",
                "45m",
                "--poll-interval",
                "0s",
            ),
        )

        assertEquals(0, result.statusCode, result.stderr)
        assertTrue(result.stdout.contains("License report for $COMPONENT:$VERSION"), result.stdout)
    }

    @Test
    @DisplayName("arguments the runner cannot read still remove the previous run's output, so it is not published again")
    fun badArgumentsRemovePreviousOutput() {
        val outputDir = Files.createDirectories(workDir.resolve("report-dir"))
        val oldReport = Files.writeString(outputDir.resolve("license-report.json"), "{}")
        val oldZip = Files.write(outputDir.resolve("$COMPONENT-0.9-licenses.zip"), byteArrayOf(1))
        val originalOut = System.out
        System.setOut(PrintStream(ByteArrayOutputStream(), true))
        try {
            main(arrayOf("--component", COMPONENT, "--version", VERSION, "--output-dir", outputDir.toString(), "--timeout", "forever"))
        } finally {
            System.setOut(originalOut)
        }

        assertFalse(Files.exists(oldReport))
        assertFalse(Files.exists(oldZip))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["--output-dir a --output-dir b", "--output-dir=a --output-dir b", "--output-dir a --output-dir=b"])
    @DisplayName("the output directory read without Clikt is the last one given, as Clikt reads it")
    fun lastOutputDirWins(arguments: String) {
        assertEquals(Path.of("b"), LicenseRunnerCommand.outputDirIn(arguments.split(" ").toTypedArray()))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "--output-dir a -- --output-dir b",
            "--output-dir a --component --output-dir=b --version 1",
            "--output-dir a --component --output-dir b",
            "--output-dir a --output-dir",
        ],
    )
    @DisplayName("tokens Clikt does not read as options are not read as the output directory either")
    fun onlyRealOptionsCount(arguments: String) {
        assertEquals(Path.of("a"), LicenseRunnerCommand.outputDirIn(arguments.split(" ").toTypedArray()))
    }

    @Test
    @DisplayName("arguments the runner cannot read are a warning, never an exception: the build step still passes")
    fun badArgumentsAreWarning() {
        val output = ByteArrayOutputStream()
        val originalOut = System.out
        System.setOut(PrintStream(output, true))
        try {
            assertDoesNotThrow {
                main(arrayOf("--component", COMPONENT, "--version", VERSION, "--output-dir", workDir.toString(), "--timeout", "forever"))
            }
        } finally {
            System.setOut(originalOut)
        }

        assertTrue(output.toString().contains("WARNING: License runner did not run"), output.toString())
    }

    @Test
    @DisplayName("no fail flag: a report with an UNKNOWN library still exits 0")
    fun violationWithoutFlagPasses() {
        serveDoneReportWithUnknownLibrary()

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = workDir.resolve("out")))

        assertEquals(0, result.statusCode, result.stderr)
        assertTrue(result.stdout.contains("WARNING: $UNKNOWN_LIBRARY is UNKNOWN"), result.stdout)
        assertEquals(emptyList<String>(), buildProblems(result.stdout))
    }

    @Test
    @DisplayName("--fail-on-unknown fails the build on an UNKNOWN library, after writing the report and the zip (D11)")
    fun failOnUnknownFails() {
        serveDoneReportWithUnknownLibrary()
        val outputDir = workDir.resolve("out")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = outputDir) + "--fail-on-unknown")

        assertEquals(1, result.statusCode, result.stdout)
        assertTrue(result.stdout.contains("ERROR: License check fails the build: $UNKNOWN_LIBRARY is UNKNOWN"), result.stdout)
        val problem = buildProblems(result.stdout).single()
        assertTrue("1 library with no known license: com.example:foo-core:1.0" in problem, problem)
        assertTrue(Files.exists(outputDir.resolve("license-report.json")))
        assertTrue(Files.exists(outputDir.resolve("$COMPONENT-$VERSION-licenses.zip")))
    }

    @Test
    @DisplayName("--fail-on-unknown: an unavailable service fails a release, never a regular build's check (D11)")
    fun unavailableWithFlag() {
        val release = LicenseRunnerCommand().test(args(url = UNREACHABLE_URL, outputDir = workDir.resolve("a")) + "--fail-on-unknown")
        val check =
            LicenseRunnerCommand().test(
                args(url = UNREACHABLE_URL, outputDir = workDir.resolve("b")) + "--fail-on-unknown" + "--check-only",
            )

        assertEquals(1, release.statusCode, release.stdout)
        assertEquals(0, check.statusCode, check.stdout)
        assertTrue("nothing was checked" in buildProblems(release.stdout).single(), release.stdout)
        assertEquals(emptyList<String>(), buildProblems(check.stdout))
    }

    @Test
    @DisplayName("a check that fails its build reports the build problem too, so the status says why")
    fun failingCheckReportsProblem() {
        answer("/rest/api/1/license-reports", report("RUNNING"))
        answer("/rest/api/1/license-reports/$REPORT_ID", REPORT_WITH_UNKNOWN.replace("\"mode\":\"FULL\"", "\"mode\":\"CHECK\""))

        val result =
            LicenseRunnerCommand().test(
                args(url = serverUrl(), outputDir = workDir.resolve("out")) + "--fail-on-unknown" + "--check-only",
            )

        assertEquals(1, result.statusCode, result.stdout)
        assertEquals(1, buildProblems(result.stdout).size, result.stdout)
    }

    @Test
    @DisplayName("a runner error that fails a release reports the build problem")
    fun runnerErrorReportsProblem() {
        serveDoneReportWithoutSummary()
        val notADirectory = Files.writeString(workDir.resolve("a-file"), "")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = notADirectory) + "--fail-on-unknown")

        assertEquals(1, result.statusCode, result.stdout)
        assertTrue("the license runner failed" in buildProblems(result.stdout).single(), result.stdout)
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "--fail-on-unknown --timeout forever",
            "--timeout forever --fail-on-disagreement",
            "--fail-on-unknown --check-only=false",
        ],
    )
    @DisplayName("arguments it cannot read fail a release that asked to fail: a typo must not pass it unchecked (review)")
    fun unreadableArgumentsFailRelease(arguments: String) {
        assertTrue(LicenseRunnerCommand.failsOnUnreadableArguments(arguments.split(" ").toTypedArray()))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "--timeout forever",
            "--fail-on-unknown --check-only --timeout forever",
            "--timeout forever -- --fail-on-unknown",
            "--component --fail-on-unknown --timeout forever",
        ],
    )
    @DisplayName("without a fail flag, or in a regular build's check, arguments it cannot read stay a warning")
    fun unreadableArgumentsWarn(arguments: String) {
        assertFalse(LicenseRunnerCommand.failsOnUnreadableArguments(arguments.split(" ").toTypedArray()))
    }

    @Test
    @DisplayName("D7: a DONE FULL report writes the JSON, the HTML, one zip per released file, and the declared ones' zips in dms/ for DMS")
    fun fullWritesPackageAndDms() {
        serveFullReport(WORKED_EXAMPLE_FILES)
        val outputDir = workDir.resolve("out")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = outputDir))

        assertEquals(0, result.statusCode, result.stderr)
        assertTrue(Files.exists(outputDir.resolve("license-report.json")))
        assertTrue(Files.readString(outputDir.resolve("license-report.html")).contains("ch.qos.logback:logback-classic:1.5.19"))
        assertEquals(
            listOf(
                "license-report.html",
                "$SERVER_ZIP_NAME",
                "acme-api-$VERSION-licenses-docker.zip",
                "other/acme-tools-$VERSION.jar.zip",
            ),
            zipEntries(Files.readAllBytes(outputDir.resolve("$COMPONENT-$VERSION-licenses.zip"))),
        )
        val dms = outputDir.resolve("dms").toRealPath()
        assertEquals(
            setOf(SERVER_ZIP_NAME, "acme-api-$VERSION-licenses-docker.zip"),
            Files.list(dms).use { files -> files.map { it.fileName.toString() }.toList().toSet() },
        )
        assertEquals(
            listOf(
                coordinatesMessage(
                    "${dms.resolve(SERVER_ZIP_NAME).toUri()}?artifactId=acme-server&classifier=licenses-zip",
                    "${dms.resolve("acme-api-$VERSION-licenses-docker.zip").toUri()}?artifactId=acme-api&classifier=licenses-docker",
                ),
            ),
            coordinatesMessages(result.stdout),
        )
    }

    @Test
    @DisplayName("two declared files whose DMS names still clash stay out of DMS with a warning; the rest is published")
    fun unresolvedClashIsLeftOut() {
        serveFullReport(
            """
            [{"entry":"com.a:app:zip","kind":"MAVEN","declared":true,"folder":"a"},
             {"entry":"com_a:app:zip","kind":"MAVEN","declared":true,"folder":"b"},
             {"entry":"com.a:other:zip","kind":"MAVEN","declared":true,"folder":"c"}]
            """.trimIndent(),
            folders = listOf("a", "b", "c"),
        )
        val outputDir = workDir.resolve("out")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = outputDir))

        assertEquals(0, result.statusCode, result.output)
        val dms = outputDir.toRealPath().resolve("dms")
        assertEquals(
            listOf(
                coordinatesMessage("${dms.resolve("other-$VERSION-licenses-zip.zip").toUri()}?artifactId=other&classifier=licenses-zip"),
            ),
            coordinatesMessages(result.stdout),
        )
        val warning = result.stdout.lines().single { it.startsWith("WARNING:") && "DMS" in it }
        assertTrue("com.a:app:zip" in warning && "com_a:app:zip" in warning, warning)
    }

    @Test
    @DisplayName("a comma in the output path is percent-encoded, since DMS splits the coordinates on commas")
    fun commaInPathIsEncoded() {
        serveFullReport("""[{"entry":"com.a:app:zip","kind":"MAVEN","declared":true,"folder":"a"}]""", folders = listOf("a"))
        val outputDir = workDir.resolve("build,checkout/out")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = outputDir))

        val coordinates = coordinatesMessages(result.stdout).single().substringAfter("value='").substringBeforeLast("']")
        assertFalse(',' in coordinates, coordinates)
        assertTrue("build%2Ccheckout" in coordinates, coordinates)
        assertTrue(Files.exists(Path.of(URI(coordinates.substringBefore('?')))))
    }

    @Test
    @DisplayName("two declared files with the same name from different groups both go to DMS, each with its group")
    fun clashInCoordinates() {
        serveFullReport(
            """
            [{"entry":"com.a:app:zip","kind":"MAVEN","declared":true,"folder":"a"},
             {"entry":"com.b:app:zip","kind":"MAVEN","declared":true,"folder":"b"}]
            """.trimIndent(),
            folders = listOf("a", "b"),
        )
        val outputDir = workDir.resolve("out")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = outputDir))

        val dms = outputDir.resolve("dms").toRealPath()
        assertEquals(
            listOf(
                coordinatesMessage(
                    "${dms.resolve("app-$VERSION-licenses-zip-com_a.zip").toUri()}?artifactId=app&classifier=licenses-zip-com_a",
                    "${dms.resolve("app-$VERSION-licenses-zip-com_b.zip").toUri()}?artifactId=app&classifier=licenses-zip-com_b",
                ),
            ),
            coordinatesMessages(result.stdout),
        )
    }

    @Test
    @DisplayName("a DONE FULL report with no declared file read leaves the coordinates parameter unset, so DMS uploads nothing")
    fun noDeclaredFileSetsNoCoordinates() {
        serveFullReport(
            """[{"entry":"com.a:tools:jar","kind":"MAVEN","declared":false,"folder":"a"}]""",
            folders = listOf("a"),
        )
        val outputDir = workDir.resolve("out")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = outputDir))

        assertEquals(0, result.statusCode, result.stderr)
        assertEquals(emptyList<String>(), coordinatesMessages(result.stdout))
        assertFalse(Files.exists(outputDir.resolve("dms")))
    }

    @Test
    @DisplayName("a DONE CHECK report writes the JSON and the HTML, and no zip or dms/")
    fun checkWritesHtmlOnly() {
        answer("/rest/api/1/license-reports", report("RUNNING"))
        answer("/rest/api/1/license-reports/$REPORT_ID", REPORT_WITH_UNKNOWN.replace("\"mode\":\"FULL\"", "\"mode\":\"CHECK\""))
        val outputDir = workDir.resolve("out")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = outputDir) + "--check-only")

        assertEquals(emptyList<String>(), coordinatesMessages(result.stdout))
        assertTrue(Files.exists(outputDir.resolve("license-report.json")))
        assertTrue(Files.exists(outputDir.resolve("license-report.html")))
        assertFalse(Files.exists(outputDir.resolve("$COMPONENT-$VERSION-licenses.zip")))
        assertFalse(Files.exists(outputDir.resolve("dms")))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["EXCLUDED", "FAILED"])
    @DisplayName("an EXCLUDED or FAILED report writes the JSON and an HTML that says why, and no dms/")
    fun notDoneWritesHtmlOnly(status: String) {
        answer("/rest/api/1/license-reports", report("RUNNING"))
        answer(
            "/rest/api/1/license-reports/$REPORT_ID",
            """{"id":"$REPORT_ID","component":"$COMPONENT","version":"$VERSION","status":"$status",""" +
                """"exclusionReason":"Built with WHISKEY","error":"Xray did not answer"}""",
        )
        val outputDir = workDir.resolve("out")

        val result = LicenseRunnerCommand().test(args(url = serverUrl(), outputDir = outputDir))

        assertEquals(0, result.statusCode, result.stderr)
        assertTrue(Files.exists(outputDir.resolve("license-report.json")))
        assertTrue(
            Files.readString(outputDir.resolve("license-report.html")).contains(
                if (status ==
                    "EXCLUDED"
                ) {
                    "Built with WHISKEY"
                } else {
                    "Xray did not answer"
                },
            ),
        )
        assertFalse(Files.exists(outputDir.resolve("dms")))
        assertEquals(emptyList<String>(), coordinatesMessages(result.stdout))
    }

    private fun coordinatesMessage(vararg coordinates: String) =
        "##teamcity[setParameter name='DMS_LICENSES_ARTIFACTS_COORDINATES' value='${coordinates.joinToString(",")}']"

    private fun coordinatesMessages(stdout: String) = stdout.lines().filter { "DMS_LICENSES_ARTIFACTS_COORDINATES" in it }

    private fun serveFullReport(
        releasedFiles: String,
        folders: List<String> = listOf("acme-server-$VERSION.zip", "octopusden_acme-api_$VERSION", "acme-tools-$VERSION.jar"),
    ) {
        answer("/rest/api/1/license-reports", report("RUNNING"))
        answer(
            "/rest/api/1/license-reports/$REPORT_ID",
            REPORT_WITH_UNKNOWN.replace("\"missingLicenseTexts\":[]", "\"missingLicenseTexts\":[],\"releasedFiles\":$releasedFiles"),
        )
        val zip = serviceZip(folders)
        server.createContext("/rest/api/1/license-reports/$REPORT_ID/files") { exchange ->
            exchange.sendResponseHeaders(HTTP_OK, zip.size.toLong())
            exchange.responseBody.use { it.write(zip) }
        }
    }

    private fun serviceZip(folders: List<String>): ByteArray {
        val xml = requireNotNull(javaClass.getResourceAsStream("/licenses.xml")).use { it.readAllBytes() }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            folders.forEach { folder ->
                zip.putNextEntry(ZipEntry("$folder/licenses.xml"))
                zip.write(xml)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun zipEntries(zip: ByteArray) =
        ZipInputStream(ByteArrayInputStream(zip)).use { input -> generateSequence { input.nextEntry }.map { it.name }.toList() }

    private fun serveDoneReportWithUnknownLibrary() {
        answer("/rest/api/1/license-reports", report("RUNNING"))
        answer("/rest/api/1/license-reports/$REPORT_ID", REPORT_WITH_UNKNOWN)
        server.createContext("/rest/api/1/license-reports/$REPORT_ID/files") { exchange ->
            exchange.sendResponseHeaders(HTTP_OK, EMPTY_ZIP.size.toLong())
            exchange.responseBody.use { it.write(EMPTY_ZIP) }
        }
    }

    private fun buildProblems(stdout: String) = stdout.lines().filter { it.startsWith("##teamcity[buildProblem ") }

    private fun serveDoneReportWithoutSummary() {
        answer("/rest/api/1/license-reports", report("RUNNING"))
        answer("/rest/api/1/license-reports/$REPORT_ID", report("DONE"))
        server.createContext("/rest/api/1/license-reports/$REPORT_ID/files") { exchange ->
            exchange.sendResponseHeaders(HTTP_OK, EMPTY_ZIP.size.toLong())
            exchange.responseBody.use { it.write(EMPTY_ZIP) }
        }
    }

    private fun answer(
        path: String,
        body: String,
    ) {
        server.createContext(path) { exchange ->
            val bytes = body.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(HTTP_OK, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
    }

    private fun serverUrl() = "http://localhost:${server.address.port}"

    private fun args(
        url: String,
        outputDir: Path,
    ) = listOf(
        "--url",
        url,
        "--component",
        COMPONENT,
        "--version",
        VERSION,
        "--output-dir",
        outputDir.toString(),
        "--poll-interval",
        "PT0S",
        // Short against an unreachable service, so the run ends instead of being retried for real; long
        // enough otherwise that a loaded machine finishes the run before it times out.
        "--timeout",
        if (url == UNREACHABLE_URL) "PT1S" else "PT30S",
    )

    private companion object {
        const val REPORT_ID = "report-1"
        const val COMPONENT = "some-component"
        const val VERSION = "1.2.3"
        const val HTTP_OK = 200
        const val UNREACHABLE_URL = "http://localhost:1"
        val EMPTY_ZIP = byteArrayOf(0x50, 0x4b, 0x05, 0x06, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

        const val UNKNOWN_LIBRARY = "pkg:maven/com.example/foo-core@1.0"
        val REPORT_WITH_UNKNOWN =
            """
            {"id":"$REPORT_ID","component":"$COMPONENT","version":"$VERSION","status":"DONE","mode":"FULL",
             "summary":{"inputs":{"licenseRegistryCommit":"a1b2c3d","generatedAt":"2026-11-19T10:00:00Z","serviceVersion":"1.0.0"},
              "trust":{"level":"HIGH","reasons":[],"files":[]},
              "libraryCounts":{"ALLOWED":0,"NOT_ALLOWED":0,"UNKNOWN":1,"UNIDENTIFIED":0},
              "violations":[{"library":"$UNKNOWN_LIBRARY","verdict":"UNKNOWN","licenses":[],"files":["app.jar"],"preliminary":false}],
              "missingLicenseTexts":[]}}
            """.trimIndent()

        const val SERVER_ZIP_NAME = "acme-server-$VERSION-licenses-zip.zip"
        val WORKED_EXAMPLE_FILES =
            """
            [{"entry":"com.example.acme:acme-server:zip","kind":"MAVEN","declared":true,"folder":"acme-server-$VERSION.zip"},
             {"entry":"octopusden/acme-api:$VERSION","kind":"DOCKER","declared":true,"folder":"octopusden_acme-api_$VERSION"},
             {"entry":"com.example.acme:acme-tools:jar","kind":"MAVEN","declared":false,"folder":"acme-tools-$VERSION.jar"},
             {"entry":"com.example.acme:acme-docs:zip","kind":"MAVEN","declared":true,"folder":null}]
            """.trimIndent()

        fun report(status: String) = """{"id":"$REPORT_ID","component":"$COMPONENT","version":"$VERSION","status":"$status"}"""
    }
}
