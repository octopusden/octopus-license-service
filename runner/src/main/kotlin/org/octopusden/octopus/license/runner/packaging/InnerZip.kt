package org.octopusden.octopus.license.runner.packaging

/**
 * One released file's license files, zipped on their own.
 *
 * @param entry the released file it is for; null for a folder the summary does not list.
 * @param dmsName its `compliance-artifacts` name; null when it has none, as for a file share.
 */
internal class InnerZip(
    val name: String,
    val entry: String?,
    val dmsName: DmsName?,
    val bytes: ByteArray,
)
