package org.octopusden.octopus.license.notices

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File

/**
 * The module reads Artifactory, and only its adapter does (design, Decision 1). Read from the
 * sources' imports, so a crossing fails here rather than in review.
 */
class PackageDependencyTest {
    private val root = File("src/main/kotlin/org/octopusden/octopus/license/notices")
    private val base = "org.octopusden.octopus.license.notices"

    private fun forbiddenImports(
        forbidden: List<String>,
        skip: (File) -> Boolean = { false },
        folder: String = ".",
    ) = File(root, folder)
        .walkTopDown()
        .filter { it.extension == "kt" && !skip(it) }
        .also { require(it.any()) { "no sources in $folder" } }
        .flatMap { file ->
            file
                .readLines()
                .filter { it.startsWith("import ") }
                .map { it.removePrefix("import ") }
                .filter { imported -> forbidden.any { imported.startsWith(it) } }
                .map { "${file.relativeTo(root)}: $it" }
        }.toList()

    @Test
    @DisplayName("the model knows nothing of how a notice is found")
    fun model() {
        assertEquals(emptyList<String>(), forbiddenImports(listOf("$base.impl"), folder = "model"))
    }

    @Test
    @DisplayName("nothing reaches the wire, Spring, Micrometer, a published client, or another module's internals")
    fun boundaries() {
        assertEquals(
            emptyList<String>(),
            forbiddenImports(
                listOf(
                    "org.octopusden.octopus.infrastructure",
                    "feign",
                    "org.springframework",
                    "io.micrometer",
                    "org.octopusden.octopus.license.core",
                    "org.octopusden.octopus.license.files",
                    "org.octopusden.octopus.license.trust",
                    "org.octopusden.octopus.license.inventory.impl",
                    "org.octopusden.octopus.license.policy.impl",
                    "org.octopusden.octopus.license.evaluation.impl",
                ),
            ),
        )
    }

    @Test
    @DisplayName("only the adapter makes a call (D8)")
    fun onlyTheAdapterCalls() {
        assertEquals(
            emptyList<String>(),
            forbiddenImports(listOf("java.net", "java.nio.file", "java.io.File"), skip = { "adapter" in it.path }),
        )
    }
}
