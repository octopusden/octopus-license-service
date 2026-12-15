package org.octopusden.octopus.license.runner

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

/** Runs the metarunner's own script, as TeamCity would after replacing its parameters, against a stub `mvn`. */
class PublishLicenseFilesToDmsTest {
    @TempDir
    private lateinit var workDir: Path

    @Test
    @DisplayName("no dms/ folder: one warning, the step passes, nothing is uploaded")
    fun noDmsFolder() {
        val run = publish()

        assertEquals(0, run.exitCode, run.output)
        assertEquals(1, run.output.lines().count { "status='WARNING'" in it }, run.output)
        assertEquals(emptyList<String>(), run.calls)
    }

    @Test
    @DisplayName("an empty manifest: one warning, the step passes, nothing is uploaded")
    fun emptyManifest() {
        manifest()

        val run = publish()

        assertEquals(0, run.exitCode, run.output)
        assertTrue("status='WARNING'" in run.output, run.output)
        assertEquals(emptyList<String>(), run.calls)
    }

    @Test
    @DisplayName("every line is uploaded, with its type, artifactId and classifier, and no classifier for -")
    fun uploadsEveryLine() {
        manifest(SERVER_LINE, API_LINE, REPORT_LINE)

        val run = publish()

        assertEquals(0, run.exitCode, run.output)
        val dms = workDir.resolve("license-report/dms").toRealPath()
        assertEquals(
            listOf(
                "compliance-artifacts file://$dms/$SERVER_ZIP?artifactId=acme-server&classifier=licenses-zip",
                "compliance-artifacts file://$dms/$API_ZIP?artifactId=acme-api&classifier=licenses-docker",
                "report file://$dms/license-report.html?artifactId=license-report",
            ),
            run.calls,
        )
        assertTrue(
            run.args.all { "-Dcomponent=acme" in it && "-Dversion=2.4.0" in it && "-DvalidationLog=dms.log" in it },
            run.args.toString(),
        )
        assertTrue(
            run.args.all {
                it.startsWith("org.octopusden.octopus.dms:maven-dms-plugin:2.1.5:upload-artifacts -B -Pstaging ")
            },
            run.args.toString(),
        )
    }

    @Test
    @DisplayName("one failed upload: the others are still tried, a build problem names it, the step fails")
    fun failedUploadFailsAfterTheRest() {
        manifest(SERVER_LINE, API_LINE, REPORT_LINE)

        val run = publish(failOn = API_ZIP)

        assertEquals(1, run.exitCode, run.output)
        assertEquals(3, run.calls.size, run.output)
        assertEquals(1, run.output.lines().count { "##teamcity[buildProblem" in it }, run.output)
        assertTrue("Upload of $API_ZIP to DMS failed" in run.output, run.output)
    }

    @Test
    @DisplayName("a version already published in DMS: one warning, the step passes, nothing is uploaded")
    fun publishedVersionUploadsNothing() {
        manifest(SERVER_LINE, API_LINE, REPORT_LINE)

        val run = publish(versions = versionsJson(published = true))

        assertEquals(0, run.exitCode, run.output)
        assertEquals(1, run.output.lines().count { "status='WARNING'" in it }, run.output)
        assertTrue("already published" in run.output, run.output)
        assertEquals(emptyList<String>(), run.calls)
    }

    @Test
    @DisplayName("another version published, this one not: every line is uploaded")
    fun otherPublishedVersionDoesNotCount() {
        manifest(SERVER_LINE, REPORT_LINE)

        val run = publish(versions = versionsJson(published = false, otherPublished = "2.4.0.1"))

        assertEquals(0, run.exitCode, run.output)
        assertEquals(2, run.calls.size, run.output)
    }

    @Test
    @DisplayName("DMS can't say whether the version is published: one warning, every line is uploaded")
    fun unknownStatusStillUploads() {
        manifest(SERVER_LINE, REPORT_LINE)

        val run = publish(versions = null)

        assertEquals(0, run.exitCode, run.output)
        assertTrue("Could not read the DMS status" in run.output, run.output)
        assertEquals(2, run.calls.size, run.output)
    }

    @Test
    @DisplayName("the status check asks the component's versions with the token, or user and password without one")
    fun statusCheckCredentials() {
        manifest(REPORT_LINE)

        val withToken = publish(token = "t0k3n")
        assertEquals(listOf("$DMS_URL/rest/api/3/components/acme/versions"), withToken.curlUrls)
        assertEquals(listOf("header = \"Authorization: Bearer t0k3n\""), withToken.curlConfig)

        val withUser = publish(token = "")
        assertEquals(listOf("user = \"publisher:secret\""), withUser.curlConfig)
    }

    private fun versionsJson(
        published: Boolean,
        otherPublished: String? = null,
    ): String {
        val other = otherPublished?.let { """,{"component":"acme","version":"$it","published":true}""" } ?: ""
        return """{"versions":[{"component":"acme","version":"2.4.0","published":$published,"status":"RELEASE"}$other]}"""
    }

    private fun manifest(vararg lines: String) {
        val dms = Files.createDirectories(workDir.resolve("license-report/dms"))
        Files.write(dms.resolve("dms-artifacts.txt"), lines.toList())
    }

    private fun publish(
        failOn: String? = null,
        versions: String? = versionsJson(published = false),
        token: String = "t0k3n",
    ): Run {
        val buildEnv = workDir.resolve("build-env")
        val calls = workDir.resolve("mvn-calls.txt")
        val curlCalls = workDir.resolve("curl-calls.txt")
        Files.deleteIfExists(curlCalls)
        Files.deleteIfExists(Paths.get("$curlCalls.config"))
        val tools = Files.createDirectories(workDir.resolve("tools"))
        val curl = tools.resolve("curl")
        Files.writeString(
            curl,
            """
            #!/bin/bash
            cat >> "$curlCalls.config"
            echo "${'$'}{@: -1}" >> "$curlCalls"
            ${if (versions == null) "exit 22" else "cat <<'JSON'\n$versions\nJSON"}
            """.trimIndent(),
        )
        Files.setPosixFilePermissions(curl, PosixFilePermissions.fromString("rwxr-xr-x"))
        val mvn = Files.createDirectories(buildEnv.resolve("MAVEN/3.6.0/bin")).resolve("mvn")
        Files.writeString(
            mvn,
            """
            #!/bin/bash
            args="${'$'}*"
            echo "${'$'}args" >> "$calls.args"
            for a in "${'$'}@"; do case "${'$'}a" in -Dtype=*) t="${'$'}{a#-Dtype=}";; -Dartifacts.coordinates=*) c="${'$'}{a#-Dartifacts.coordinates=}";; esac; done
            echo "${'$'}t ${'$'}c" >> "$calls"
            case "${'$'}c" in *${failOn ?: "no-file-fails"}*) exit 1;; esac
            exit 0
            """.trimIndent(),
        )
        Files.setPosixFilePermissions(mvn, PosixFilePermissions.fromString("rwxr-xr-x"))
        val script =
            (PARAMETERS + ("DMS_PUBLISHER_TOKEN" to token))
                .entries
                .fold(scriptContent()) { text, (name, value) -> text.replace("%$name%", value) }
                .replace("%env.BUILD_ENV%", buildEnv.toString())
        require('%' !in script) { "A TeamCity parameter is left in the script: $script" }
        val scriptFile = Files.writeString(workDir.resolve("step.sh"), script)

        val process =
            ProcessBuilder("bash", scriptFile.toString())
                .directory(workDir.toFile())
                .apply { environment()["PATH"] = "$tools:${System.getenv("PATH")}" }
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().readText()
        check(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) { "The step did not finish" }

        fun lines(file: Path) = if (Files.exists(file)) Files.readAllLines(file) else emptyList()
        return Run(
            process.exitValue(),
            output,
            lines(calls),
            lines(Paths.get("$calls.args")),
            lines(curlCalls),
            lines(Paths.get("$curlCalls.config")),
        )
    }

    private fun scriptContent(): String {
        val xml = Paths.get("metarunners/PublishLicenseFilesToDMS.xml").toFile()
        val params = DocumentBuilderFactory
            .newInstance()
            .newDocumentBuilder()
            .parse(xml)
            .getElementsByTagName("param")
        return (0 until params.length)
            .map { params.item(it) }
            .first { it.attributes.getNamedItem("name").nodeValue == "script.content" }
            .textContent
    }

    private class Run(
        val exitCode: Int,
        val output: String,
        val calls: List<String>,
        val args: List<String>,
        val curlUrls: List<String>,
        val curlConfig: List<String>,
    )

    private companion object {
        const val TIMEOUT_SECONDS = 30L
        const val DMS_URL = "https://dms.example.com/dms-service"
        const val SERVER_ZIP = "acme-server-2.4.0-licenses-zip.zip"
        const val API_ZIP = "acme-api-2.4.0-licenses-docker.zip"
        const val SERVER_LINE = "compliance-artifacts $SERVER_ZIP acme-server licenses-zip"
        const val API_LINE = "compliance-artifacts $API_ZIP acme-api licenses-docker"
        const val REPORT_LINE = "report license-report.html license-report -"
        val PARAMETERS =
            mapOf(
                "LICENSE_OUTPUT_DIR" to "license-report",
                "COMPONENT_NAME" to "acme",
                "BUILD_VERSION" to "2.4.0",
                "DMS_PUBLISH_VALIDATION_LOG_FILE" to "dms.log",
                "DMS_MAVEN_VERSION" to "3.6.0",
                "DMS_JDK_VERSION" to "1.8",
                "DMS_CLIENT_VERSION" to "2.1.5",
                "DMS_STANDARD_PARAMETERS" to "-B -Pstaging",
                "DMS_JVM_OPTS" to "",
                "teamcity.agent.jvm.user.home" to "/home/agent",
                "DMS_SERVICE_URL" to DMS_URL,
                "DMS_PUBLISHER_USERNAME" to "publisher",
                "DMS_PUBLISHER_PASSWORD" to "secret",
            )
    }
}
