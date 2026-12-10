package org.octopusden.octopus.license.policy.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.policy.impl.parser.policy
import org.octopusden.octopus.license.policy.impl.parser.registryFiles

class LicensePolicyNoticeListsTest {
    @Test
    @DisplayName("a license on licenses-copyright.txt requires its holders, not its NOTICE file (D11)")
    fun copyrightList() {
        val policy = policy(registryFiles(copyright = "MIT"))
        assertTrue(policy.requiresCopyright("MIT"))
        assertFalse(policy.requiresNoticeFile("MIT"))
    }

    @Test
    @DisplayName("a license on licenses-notice-file.txt requires its NOTICE file, not its holders (D11)")
    fun noticeFileList() {
        val policy = policy(registryFiles(noticeFile = "Apache-2.0"))
        assertTrue(policy.requiresNoticeFile("Apache-2.0"))
        assertFalse(policy.requiresCopyright("Apache-2.0"))
    }

    @Test
    @DisplayName("a license may be on both lists")
    fun bothLists() {
        val policy = policy(registryFiles(copyright = "Apache-2.0", noticeFile = "Apache-2.0"))
        assertTrue(policy.requiresCopyright("Apache-2.0"))
        assertTrue(policy.requiresNoticeFile("Apache-2.0"))
    }

    @Test
    @DisplayName("a synonym merged into a listed license is on the list too (D5)")
    fun synonym() {
        val policy = policy(registryFiles(whitelist = "CDDL-1.0", merges = "CDDL-1.0|CDDL-1.0-GPL-2.0", copyright = "CDDL-1.0"))
        assertTrue(policy.requiresCopyright("CDDL-1.0-GPL-2.0"))
    }

    @Test
    @DisplayName("a name listed in another case matches the whitelisted spelling (D5)")
    fun anotherCase() {
        assertTrue(policy(registryFiles(copyright = "mit")).requiresCopyright("MIT"))
    }

    @Test
    @DisplayName("a license on neither list requires neither")
    fun unlisted() {
        val policy = policy(registryFiles(copyright = "MIT", noticeFile = "Apache-2.0"))
        assertFalse(policy.requiresCopyright("BORLAND"))
        assertFalse(policy.requiresNoticeFile("BORLAND"))
    }

    @Test
    @DisplayName("blank and # lines are ignored, and | separates names as in the whitelist")
    fun format() {
        val policy = policy(registryFiles(copyright = "# licenses whose holders ship with the text\n\nMIT|BSD-3-Clause\n"))
        assertTrue(policy.requiresCopyright("MIT"))
        assertTrue(policy.requiresCopyright("BSD-3-Clause"))
        assertFalse(policy.requiresCopyright("# licenses whose holders ship with the text"))
    }

    @Test
    @DisplayName("without either file nothing is required, and neither absence is a problem (D11)")
    fun absent() {
        val policy = policy(registryFiles())
        assertFalse(policy.copyrightRequired)
        assertFalse(policy.noticeFileRequired)
        assertFalse(policy.requiresCopyright("MIT"))
        assertEquals(emptyList<String>(), policy.problems)
    }

    @Test
    @DisplayName("a list with only comments lists nothing")
    fun onlyComments() {
        val policy = policy(registryFiles(copyright = "# none yet", noticeFile = "# none yet"))
        assertFalse(policy.copyrightRequired)
        assertFalse(policy.noticeFileRequired)
    }

    @Test
    @DisplayName("a list that names a license is required")
    fun required() {
        val policy = policy(registryFiles(copyright = "MIT", noticeFile = "Apache-2.0"))
        assertTrue(policy.copyrightRequired)
        assertTrue(policy.noticeFileRequired)
    }
}
