package org.octopusden.octopus.license.runner.buildstep

/** TeamCity service messages the runner prints for the build to read. */
object TeamCityMessage {
    fun setParameter(
        name: String,
        value: String,
    ) = "##teamcity[setParameter name='${escape(name)}' value='${escape(value)}']"

    private fun escape(text: String) =
        text
            .replace("|", "||")
            .replace("'", "|'")
            .replace("[", "|[")
            .replace("]", "|]")
            .replace("\n", "|n")
            .replace("\r", "|r")
}
