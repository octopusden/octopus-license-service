package org.octopusden.octopus.license.policy.impl.parser

import org.octopusden.octopus.license.policy.exception.InvalidLicenseRegistryException
import org.octopusden.octopus.license.policy.model.LicensePolicy
import org.octopusden.octopus.license.policy.model.LicenseText
import org.octopusden.octopus.license.policy.model.NameLookup
import org.octopusden.octopus.license.policy.model.OverrideRule
import org.octopusden.octopus.license.policy.model.OverrideVersions
import org.octopusden.octopus.license.policy.model.PackageCoordinates
import org.octopusden.releng.versions.NumericVersionFactory
import org.octopusden.releng.versions.VersionNames
import org.octopusden.releng.versions.VersionRangeFactory
import java.io.StringReader
import java.util.Properties

/**
 * Turns the license registry's files, as read at one commit, into a [LicensePolicy]. Pure: the
 * adapter that reads Bitbucket pushes the files in.
 *
 * Strict on structure, lenient on content (D4): a registry that allows nothing is refused, a single
 * bad line becomes one of the policy's problems.
 */
object LicenseRegistryParser {
    private const val WHITELIST = "licenses-whitelist.txt"
    private const val HIDDEN = "licenses-hidden.txt"
    private const val MERGES = "merges.txt"
    private const val OVERRIDES = "thirdparty-licenses.properties"
    private const val TEXTS = "licenses.properties"
    private const val TEXTS_DIRECTORY = "licenses/"

    // Absent is the deliberate "off" before rollout, so neither is in OPTIONAL_FILES: no problem when missing.
    private const val COPYRIGHT = "licenses-copyright.txt"
    private const val NOTICE_FILE = "licenses-notice-file.txt"
    private val OPTIONAL_FILES = listOf(HIDDEN, MERGES, OVERRIDES, TEXTS)
    private const val BYTE_ORDER_MARK = "\uFEFF"

    // The names the Maven plugin parses override versions with: none, so only plain numbers count (D6).
    private val versionNames = VersionNames("", "", "")
    private val rangeFactory = VersionRangeFactory(versionNames)

    /**
     * @param registryFiles file contents by their path in the registry, `licenses/` texts included.
     * @throws InvalidLicenseRegistryException no whitelist, or one that names no license.
     */
    fun parse(
        registryFiles: Map<String, String>,
        commit: String,
    ): LicensePolicy {
        // An editor that saves with a byte order mark would otherwise glue it to the file's first name or key.
        val files = registryFiles.mapValues { (_, content) -> content.removePrefix(BYTE_ORDER_MARK) }
        val whitelist = listedNames(files[WHITELIST].orEmpty())
        if (whitelist.isEmpty()) {
            throw InvalidLicenseRegistryException("$WHITELIST is missing or names no license at $commit")
        }
        val problems = OPTIONAL_FILES.filterNot { it in files }.mapTo(mutableListOf()) { "$it is missing at $commit; read as empty" }
        val hidden = listedNames(files[HIDDEN].orEmpty())
        val canonicalNames = canonicalNames(files[MERGES].orEmpty(), whitelist + hidden, problems)
        return LicensePolicy(
            commit = commit,
            problems = problems,
            whitelist = whitelist,
            hidden = hidden,
            canonicalNames = canonicalNames,
            overrides = overrides(files[OVERRIDES].orEmpty(), problems),
            texts = texts(files, canonicalNames, problems),
            versionFactory = NumericVersionFactory(versionNames),
            copyrightLicenses = listedNames(files[COPYRIGHT].orEmpty()),
            noticeFileLicenses = listedNames(files[NOTICE_FILE].orEmpty()),
            exceptions = files[ExceptionRules.FILE]?.let { ExceptionRules.parse(it, problems) }.orEmpty(),
        )
    }

    /**
     * Each name to its canonical spelling (D5). A `merges.txt` line wins over a list's own spelling,
     * so a whitelisted synonym such as `CDDL-1.0-GPL-2.0` still reads as `CDDL-1.0`. Only a name
     * written the same way on two lines is a problem: the plugin fails the build on it.
     */
    private fun canonicalNames(
        merges: String,
        listed: Set<String>,
        problems: MutableList<String>,
    ): NameLookup<String> {
        val merged = mutableMapOf<String, String>()
        lines(merges).forEach { line ->
            val group = names(line)
            group.distinct().forEach { name ->
                val earlier = merged.putIfAbsent(name, group.first())
                if (earlier != null) {
                    problems += "$MERGES: '$name' is merged into '$earlier' already; its line for '${group.first()}' is ignored for it"
                }
            }
        }
        return NameLookup(merged.toList() + listed.map { it to it })
    }

    private fun overrides(
        text: String,
        problems: MutableList<String>,
    ): List<OverrideRule> =
        properties(OVERRIDES, text).mapNotNull { (key, value) ->
            val licenses = names(value)
            // An empty value is the plugin's "do not override", not a mistake.
            if (licenses.isEmpty()) return@mapNotNull null
            val coordinates = OverrideKey.parse(key)
            when {
                coordinates == null ->
                    null.also { problems += "$OVERRIDES: '$key' is neither group--artifact--version nor type--namespace--name--version" }
                coordinates.type == PackageCoordinates.MAVEN && OverrideKey.isAnyType(key) ->
                    null.also {
                        problems +=
                            "$OVERRIDES: '$key' is a Maven key in four parts; the license plugins read group--artifact--version"
                    }
                else ->
                    runCatching { overrideVersions(coordinates.version) }
                        .map { OverrideRule(key, coordinates.type, coordinates.namespace, coordinates.name, it, licenses.toSet()) }
                        .onFailure { problems += "$OVERRIDES: '$key' has a version range that cannot be read" }
                        .getOrNull()
            }
        }

    /**
     * Canonical name to its text. The plugin looks texts up by merged name; so does the
     * policy. When synonyms of one license have entries, the license's own entry wins, else the
     * smallest key, and the others are problems: the plugin would never read them.
     */
    private fun texts(
        files: Map<String, String>,
        canonicalNames: NameLookup<String>,
        problems: MutableList<String>,
    ): NameLookup<LicenseText> =
        properties(TEXTS, files[TEXTS].orEmpty())
            .mapNotNull { (key, value) ->
                val name = key.trim()
                val location = value.trim()
                val text = textAt(location, files)
                if (text == null) {
                    problems += "$TEXTS: the text of '$name' is neither a $TEXTS_DIRECTORY file in the registry nor a URL: '$location'"
                }
                text?.let { TextEntry(name, canonicalNames[name] ?: name, it) }
            }.sortedWith(compareBy({ it.name != it.canonical }, { it.name }))
            .groupBy { it.canonical }
            .map { (canonical, entries) ->
                val used = entries.first()
                entries.drop(1).forEach {
                    problems += "$TEXTS: '${it.name}' and '${used.name}' both give the text of '${it.canonical}'; '${it.name}' is ignored"
                }
                canonical to used.text
            }.let { NameLookup(it) }

    private fun textAt(
        location: String,
        files: Map<String, String>,
    ): LicenseText? =
        when {
            location.startsWith("http://") || location.startsWith("https://") -> LicenseText.AtUrl(location)
            location.startsWith(TEXTS_DIRECTORY) && location in files -> LicenseText.InRegistry(location, files.getValue(location))
            else -> null
        }

    private class TextEntry(
        val name: String,
        val canonical: String,
        val text: LicenseText,
    )

    // A version opening with a bracket is meant as a range, even an unclosed one, which then fails
    // here and becomes a problem; any other means exactly that version, compared as written (D6).
    private fun overrideVersions(version: String) =
        if (version.startsWith("[") || version.startsWith("(")) {
            OverrideVersions.InRange(rangeFactory.create(version))
        } else {
            OverrideVersions.Exact(version)
        }

    /**
     * Read as the license plugins read it. `Properties` gives up on the whole file at a malformed
     * `\\u` escape, so the file is unreadable and the registry invalid, never silently empty.
     */
    private fun properties(
        file: String,
        text: String,
    ): List<Pair<String, String>> {
        val properties =
            try {
                Properties().apply { load(StringReader(text)) }
            } catch (e: IllegalArgumentException) {
                throw InvalidLicenseRegistryException("$file cannot be read: ${e.message}", e)
            }
        return properties.map { (key, value) -> key.toString() to value.toString() }
    }

    private fun listedNames(text: String) = lines(text).flatMap { names(it) }.toSet()

    private fun lines(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    private fun names(text: String) = text.split('|').map { it.trim() }.filter { it.isNotEmpty() }
}
