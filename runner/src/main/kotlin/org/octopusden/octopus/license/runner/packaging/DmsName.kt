package org.octopusden.octopus.license.runner.packaging

/**
 * The `compliance-artifacts` name of a released file's license zip. DMS fixes the groupId, so the
 * artifactId and classifier are what the Delivery Portal matches on (publish design, D4).
 */
internal data class DmsName(
    val artifactId: String,
    val classifier: String,
) {
    /** What DMS calls the uploaded file. */
    fun fileName(version: String) = "$artifactId-$version-$classifier.zip"
}
