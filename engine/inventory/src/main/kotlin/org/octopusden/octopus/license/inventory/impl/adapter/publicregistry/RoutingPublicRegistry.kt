package org.octopusden.octopus.license.inventory.impl.adapter.publicregistry

import org.octopusden.octopus.license.inventory.exception.PublicRegistryUnavailableException
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client.CocoaPodsTrunkClient
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client.DepsDevClient
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client.GitHubClient
import org.octopusden.octopus.license.inventory.impl.adapter.publicregistry.client.PubDevClient
import org.octopusden.octopus.license.inventory.impl.port.PublicRegistry
import org.octopusden.octopus.license.inventory.impl.port.data.PublicLicenses
import org.octopusden.octopus.license.inventory.model.PackageId

/**
 * One scan's view of the public registries: which registry answers which package type, each key
 * asked once in the scan, and a registry that failed not asked again in it (public sources design,
 * D1, D2, D6). Not thread-safe; one scan runs on one thread.
 */
internal class RoutingPublicRegistry(
    private val sources: PublicSources,
) : PublicRegistry {
    private sealed interface Lookup<out T> {
        data class Known<T>(
            val value: T?,
        ) : Lookup<T>

        data object Unavailable : Lookup<Nothing>
    }

    private val asked = HashMap<String, Any?>()
    private val failed = linkedMapOf<String, Int>()

    override fun licensesOf(id: PackageId.Purl): PublicLicenses? =
        when (id.type) {
            GOLANG -> goLicenses(id)
            PUB -> ask(PubDevClient.SOURCE, "pub:${id.name}") { sources.pubDev.licenses(id.name) }.value()?.latest()
            COCOAPODS -> {
                val pod = id.name.substringBefore('/')
                val version = id.version.substringBefore('#')
                ask(CocoaPodsTrunkClient.SOURCE, "pod:$pod@$version") { sources.cocoaPods.license(pod, version) }.value()?.exact()
            }
            SWIFT -> gitHubLicense(id.name)
            else -> null
        }

    override fun mavenIdBySha256(
        sha256: String,
        fileName: String,
    ): PackageId.Purl? {
        val candidates = ask(DepsDevClient.SOURCE, "sha256:$sha256") { sources.depsDev.mavenBySha256(sha256) }.value().orEmpty()
        val stem = fileName.substringBeforeLast('.')
        return candidates.firstOrNull { candidate ->
            val artifact = candidate.name.substringAfter('/')
            artifact in stem || stem in artifact
        } ?: candidates.minByOrNull { it.toString() }
    }

    override fun unavailable(): Map<String, Int> = failed.toMap()

    /** A build hash or `(devel)` is no module version: the module was built from a source tree, so only its repository can tell. */
    private fun goLicenses(id: PackageId.Purl): PublicLicenses? {
        val version = id.version
        if (version.isNotEmpty() && version != DEVEL && !BUILD_HASH.matches(version)) {
            val moduleVersion = if (version.startsWith('v')) version else "v$version"
            val lookup = ask(DepsDevClient.SOURCE, "go:${id.name}@$moduleVersion") { sources.depsDev.goLicenses(id.name, moduleVersion) }
            when (lookup) {
                is Lookup.Unavailable -> return null
                is Lookup.Known -> lookup.value?.let { return it.exact() }
            }
        }
        return gitHubLicense(id.name)
    }

    /** `github.com/{owner}/{repository}/…` names its repository; any other path names none. */
    private fun gitHubLicense(path: String): PublicLicenses? {
        val parts = path.split('/')
        if (parts.size < GITHUB_PATH_PARTS || parts[0] != GITHUB_HOST) return null
        val owner = parts[1]
        val repository = parts[2].removeSuffix(".git")
        return ask(GitHubClient.SOURCE, "github:$owner/$repository") { sources.gitHub.repositoryLicense(owner, repository) }
            .value()
            ?.latest()
    }

    private fun <T> ask(
        source: String,
        key: String,
        call: () -> T?,
    ): Lookup<T> {
        if (source in failed) {
            failed.merge(source, 1, Int::plus)
            return Lookup.Unavailable
        }
        if (asked.containsKey(key)) {
            @Suppress("UNCHECKED_CAST")
            return Lookup.Known(asked[key] as T?)
        }
        return try {
            Lookup.Known(sources.cache.answer(key, call).also { asked[key] = it })
        } catch (_: PublicRegistryUnavailableException) {
            failed.merge(source, 1, Int::plus)
            Lookup.Unavailable
        }
    }

    private fun <T> Lookup<T>.value(): T? = (this as? Lookup.Known)?.value

    private fun Set<String>.exact() = PublicLicenses(this, exactVersion = true)

    /** pub.dev and GitHub answer for the latest version or the default branch, whatever version is asked. */
    private fun Set<String>.latest() = PublicLicenses(this, exactVersion = false)

    private companion object {
        const val GOLANG = "golang"
        const val PUB = "pub"
        const val COCOAPODS = "cocoapods"
        const val SWIFT = "swift"
        const val DEVEL = "(devel)"
        const val GITHUB_HOST = "github.com"
        const val GITHUB_PATH_PARTS = 3
        val BUILD_HASH = Regex("[0-9a-f]{64}")
    }
}
