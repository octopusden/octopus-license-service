package org.octopusden.octopus.license.runner.buildstep

data class LogLine(
    val text: String,
    val warning: Boolean = false,
)
