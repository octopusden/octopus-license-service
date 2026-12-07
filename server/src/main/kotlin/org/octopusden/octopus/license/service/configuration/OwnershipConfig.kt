package org.octopusden.octopus.license.service.configuration

import org.octopusden.octopus.license.inventory.model.OwnershipRules
import org.octopusden.octopus.license.inventory.model.PackageId
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** What is ours, read from `license-service.ownership`: the scan follows our archives and evaluation calls them internal. */
@Configuration
class OwnershipConfig(
    private val properties: LicenseServiceProperties,
) {
    @Bean
    fun ownershipRules(): OwnershipRules {
        val ownership = properties.ownership
        val internalNames = ownership.internalNames.mapValues { (_, names) -> names.trimmed() }.filterValues { it.isNotEmpty() }
        require(PackageId.MAVEN !in internalNames) {
            "license-service.ownership.internal-names has a maven key: Maven groups go in license-service.ownership.internal-groups"
        }
        return OwnershipRules(
            ownership.internalGroups.required("license-service.ownership.internal-groups"),
            (ownership.ownRepositories.trimmed() + ownership.ownRepositoryPrefixes.trimmed().flatMap(OwnershipRules::patternsOfPrefix))
                .also { require(it.isNotEmpty()) { "license-service.ownership.own-repositories is not set" } },
            internalNames,
        )
    }

    private fun List<String>.trimmed() = map { it.trim() }.filter { it.isNotEmpty() }

    private fun List<String>.required(setting: String) = trimmed().also { require(it.isNotEmpty()) { "$setting is not set" } }
}
