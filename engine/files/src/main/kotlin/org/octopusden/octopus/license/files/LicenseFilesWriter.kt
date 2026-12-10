package org.octopusden.octopus.license.files

import org.octopusden.octopus.license.evaluation.model.LicenseAssessment
import org.octopusden.octopus.license.files.impl.FolderPlanner
import org.octopusden.octopus.license.files.impl.HoldersBlock
import org.octopusden.octopus.license.files.impl.LicenseTextFiles
import org.octopusden.octopus.license.files.impl.LicensesXml
import org.octopusden.octopus.license.files.impl.NotCheckedText
import org.octopusden.octopus.license.files.impl.NoticeFilesText
import org.octopusden.octopus.license.files.impl.ThirdPartyText
import org.octopusden.octopus.license.files.model.FileFolder
import org.octopusden.octopus.license.files.model.LicenseFiles
import org.octopusden.octopus.license.files.model.NamedFile
import org.octopusden.octopus.license.inventory.model.PackageId
import org.octopusden.octopus.license.notices.model.CopyrightNotice
import org.octopusden.octopus.license.policy.model.LicensePolicy
import org.octopusden.octopus.license.policy.model.LicenseText

/**
 * Writes the license files the license plugins write, one set per released file that was read.
 * Reads no system: the texts the registry gives only as a URL are downloaded by the caller, which
 * asks [textsToDownload] first and passes what it got to [write] (D1).
 */
class LicenseFilesWriter {
    /** The URLs of the texts the listed libraries' licenses need; no registry path is among them. */
    fun textsToDownload(
        assessment: LicenseAssessment,
        policy: LicensePolicy,
    ): Set<String> =
        usedLicenses(assessment)
            .mapNotNull { (policy.text(it) as? LicenseText.AtUrl)?.url }
            .toSet()

    /**
     * @param downloaded URL to bytes, for the downloads that succeeded only.
     * @param notices the copyright notices found, for the libraries looked up; none for a `CHECK` report.
     */
    fun write(
        assessment: LicenseAssessment,
        policy: LicensePolicy,
        downloaded: Map<String, ByteArray>,
        notices: Map<PackageId.Purl, CopyrightNotice> = emptyMap(),
    ): LicenseFiles {
        val folders =
            FolderPlanner.plan(assessment).map { planned ->
                val licenses = planned.libraries.flatMap { it.licenses }.toSet()
                val noticed =
                    planned.libraries.mapNotNull { library ->
                        (library.library.id as? PackageId.Purl)?.let(notices::get)?.let { library to it }
                    }
                val blocks =
                    licenses
                        .filter(policy::requiresCopyright)
                        .associateWith { license -> noticed.filter { (library, _) -> license in library.licenses } }
                        .filterValues { it.isNotEmpty() }
                        .mapValues { HoldersBlock.render(it.value) }
                val texts = LicenseTextFiles.texts(licenses, policy, downloaded, blocks)
                val noticeFiles =
                    if (policy.noticeFileRequired) {
                        val shipped = noticed.filter { (library, _) -> library.licenses.any(policy::requiresNoticeFile) }
                        listOf(NamedFile(NoticeFilesText.FILE_NAME, NoticeFilesText.render(shipped).toByteArray()))
                    } else {
                        emptyList()
                    }
                Triple(planned, texts, noticeFiles)
            }
        return LicenseFiles(
            folders =
                folders.map { (planned, texts, noticeFiles) ->
                    FileFolder(
                        planned.name,
                        planned.releasedFile,
                        listOf(
                            NamedFile(ThirdPartyText.FILE_NAME, ThirdPartyText.render(planned.libraries).toByteArray()),
                            NamedFile(LicensesXml.FILE_NAME, LicensesXml.render(planned.libraries, policy, texts.names)),
                        ) + noticeFiles + texts.files,
                    )
                },
            missingTexts =
                folders
                    .flatMap { (_, texts, _) -> texts.missing }
                    .distinctBy { it.license }
                    .sortedBy { it.license },
            notChecked = NotCheckedText.render(assessment.inventory.releasedFiles),
        )
    }

    private fun usedLicenses(assessment: LicenseAssessment) =
        FolderPlanner.plan(assessment).flatMap { folder -> folder.libraries.flatMap { it.licenses } }.toSet()
}
