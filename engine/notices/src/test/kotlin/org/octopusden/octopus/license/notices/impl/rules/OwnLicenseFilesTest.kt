package org.octopusden.octopus.license.notices.impl.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.notices.impl.reading.TextFile

class OwnLicenseFilesTest {
    private fun paths(vararg paths: String) = OwnLicenseFiles.of(paths.map { TextFile(it, "") }).map { it.path }

    @Test
    @DisplayName("a root LICENSE and META-INF/LICENSE are both the library's own: one level deeper still counts (D3)")
    fun oneLevelDeeper() {
        assertEquals(listOf("LICENSE", "META-INF/LICENSE"), paths("LICENSE", "META-INF/LICENSE"))
    }

    @Test
    @DisplayName("a license file two levels below the shallowest belongs to copied code")
    fun copiedCode() {
        assertEquals(listOf("META-INF/LICENSE"), paths("META-INF/LICENSE", "META-INF/third_party/x/LICENSE"))
    }

    @Test
    @DisplayName("the shallowest is counted over every license file, so a package without root files keeps its own folder")
    fun shallowestAmongThem() {
        assertEquals(
            listOf("package/LICENSE", "package/lib/NOTICE"),
            paths("package/LICENSE", "package/lib/NOTICE", "package/node_modules/x/LICENSE"),
        )
    }

    @Test
    @DisplayName("no license files, none own")
    fun none() {
        assertEquals(emptyList<String>(), paths())
    }
}
