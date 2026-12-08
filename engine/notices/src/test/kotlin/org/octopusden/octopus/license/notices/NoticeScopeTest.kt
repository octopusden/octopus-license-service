package org.octopusden.octopus.license.notices

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.evaluation.model.AssessedLibrary
import org.octopusden.octopus.license.evaluation.model.LibraryVerdict
import org.octopusden.octopus.license.evaluation.model.LicenseAssessment
import org.octopusden.octopus.license.evaluation.model.SkippedPackages
import org.octopusden.octopus.license.inventory.model.FoundLibrary
import org.octopusden.octopus.license.inventory.model.LicenseInventory
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.policy.impl.parser.LicenseRegistryParser
import org.octopusden.octopus.license.policy.model.LicensePolicy
import org.octopusden.octopus.license.target.model.ComponentVersion

/** Design, Decision 11: which libraries are looked up. */
class NoticeScopeTest {
    private val policy = policy(copyright = "MIT\nEPL-1.0", noticeFile = "Apache-2.0")

    private fun policy(
        copyright: String?,
        noticeFile: String?,
    ) = LicenseRegistryParser.parse(
        listOfNotNull(
            "licenses-whitelist.txt" to "Apache-2.0|MIT|EPL-1.0|BSD-2-Clause",
            copyright?.let { "licenses-copyright.txt" to it },
            noticeFile?.let { "licenses-notice-file.txt" to it },
        ).toMap(),
        "a1b2c3d",
    )

    private fun assessed(
        id: String,
        vararg licenses: String,
        verdict: LibraryVerdict = LibraryVerdict.ALLOWED,
        found: Set<String> = licenses.toSet(),
        overridden: Boolean = false,
    ) = AssessedLibrary(FoundLibrary(PackageId.parse(id), found, emptySet(), emptySet(), false), verdict, licenses.toList(), overridden)

    private fun scope(
        vararg libraries: AssessedLibrary,
        policy: LicensePolicy = this.policy,
    ): Set<String> {
        val inventory =
            LicenseInventory(ComponentVersion("sample", "1.0"), emptyList(), emptyList(), libraries.map { it.library }, emptyList())
        val assessment = LicenseAssessment(inventory, libraries.toList(), SkippedPackages(0, 0, emptyMap()))
        return NoticeScope.libraries(assessment, policy).map { it.toString() }.toSet()
    }

    @Test
    @DisplayName("an allowed library with a license on either list is looked up; one on neither is not")
    fun lists() {
        assertEquals(
            setOf("pkg:npm/is-number@7.0.0", "pkg:maven/org.apache/commons-io@2.15.1"),
            scope(
                assessed("pkg:npm/is-number@7.0.0", "MIT"),
                assessed("pkg:maven/org.apache/commons-io@2.15.1", "Apache-2.0"),
                assessed("pkg:npm/bsd-thing@1.0.0", "BSD-2-Clause"),
            ),
        )
    }

    @Test
    @DisplayName("a dual-licensed library with one license listed is looked up")
    fun dual() {
        assertEquals(setOf("pkg:npm/dual@1.0.0"), scope(assessed("pkg:npm/dual@1.0.0", "BSD-2-Clause", "MIT")))
    }

    @Test
    @DisplayName("ours, violations, unknown licenses and unidentified files are never looked up")
    fun verdicts() {
        val others = LibraryVerdict.entries - LibraryVerdict.ALLOWED
        assertEquals(
            emptySet<String>(),
            scope(
                *others
                    .map {
                        assessed("pkg:npm/${it.name.lowercase()}@1.0.0", "MIT", verdict = it)
                    }.toTypedArray(),
            ),
        )
    }

    @Test
    @DisplayName("a checksum-only or unrecognised id has no package to read")
    fun notAPurl() {
        assertEquals(
            emptySet<String>(),
            scope(assessed("generic://sha256:${"a".repeat(64)}/lib.jar", "MIT"), assessed("cpe:2.3:a:acme:lib:1.0", "MIT")),
        )
    }

    @Test
    @DisplayName("the licenses after the registry's override are the ones checked")
    fun override() {
        assertEquals(
            setOf("pkg:maven/org.acme/now-mit@1.0"),
            scope(
                assessed("pkg:maven/org.acme/now-mit@1.0", "MIT", found = setOf("BSD-2-Clause"), overridden = true),
                assessed("pkg:maven/org.acme/was-mit@1.0", "BSD-2-Clause", found = setOf("MIT"), overridden = true),
            ),
        )
    }

    @Test
    @DisplayName("with neither list in the registry, nothing is looked up")
    fun off() {
        assertEquals(emptySet<String>(), scope(assessed("pkg:npm/is-number@7.0.0", "MIT"), policy = policy(null, null)))
    }
}
