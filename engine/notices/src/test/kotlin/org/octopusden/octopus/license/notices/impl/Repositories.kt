package org.octopusden.octopus.license.notices.impl

import org.octopusden.octopus.license.notices.model.PackageRepositories

/** The prototype's repositories, so expected paths stay its `locate` answers. */
internal val REPOSITORIES = PackageRepositories("maven-virtual", "npm", "go-virtual", "pypi", "pub-virtual")
