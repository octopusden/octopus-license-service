package org.octopusden.octopus.license.runner.buildstep

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class TeamCityMessageTest {
    @Test
    @DisplayName("setParameter writes TeamCity's service message for the name and value")
    fun setParameter() {
        assertEquals(
            "##teamcity[setParameter name='P' value='file:///a/b.zip?artifactId=b&classifier=licenses-zip']",
            TeamCityMessage.setParameter("P", "file:///a/b.zip?artifactId=b&classifier=licenses-zip"),
        )
    }

    @Test
    @DisplayName("setParameter escapes the characters TeamCity reserves: | ' [ ] and line breaks")
    fun escapesReservedCharacters() {
        assertEquals(
            "##teamcity[setParameter name='P' value='a||b|'c|[d|]e|nf|rg']",
            TeamCityMessage.setParameter("P", "a|b'c[d]e\nf\rg"),
        )
    }

    @Test
    @DisplayName("buildProblem writes the description, escaped, and the identity")
    fun buildProblem() {
        assertEquals(
            "##teamcity[buildProblem description='it|'s |[x|]' identity='some_id']",
            TeamCityMessage.buildProblem(BuildProblem("some_id", "it's [x]")),
        )
    }
}
