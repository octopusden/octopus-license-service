package org.octopusden.octopus.license.runner.packaging

internal class PackagedLicenses(
    val zip: ByteArray,
    val innerZips: List<InnerZip>,
)
