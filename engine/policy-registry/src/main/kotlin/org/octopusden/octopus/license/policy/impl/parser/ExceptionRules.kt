package org.octopusden.octopus.license.policy.impl.parser

import org.octopusden.octopus.license.policy.model.ExceptionRule
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.dataformat.yaml.YAMLMapper

/**
 * Reads `license-exceptions.yml`, a YAML list of rules. A rule that cannot be read is skipped and
 * named in the problems; the other rules hold (D2). A field the rule does not know skips it too:
 * a misspelt `components` would otherwise allow a license in every component.
 */
internal object ExceptionRules {
    const val FILE = "license-exceptions.yml"
    private const val REASON = "reason"
    private const val LICENSES = "licenses"
    private const val PACKAGES = "packages"
    private const val COMPONENTS = "components"
    private val FIELDS = setOf(REASON, LICENSES, PACKAGES, COMPONENTS)
    private val PACKAGE = Regex("""pkg:[^/@*\s]+/(@?[^@*\s]+\*?|\*)""")
    private val mapper = YAMLMapper()

    fun parse(
        text: String,
        problems: MutableList<String>,
    ): List<ExceptionRule> {
        val root =
            try {
                mapper.readTree(text)
            } catch (e: JacksonException) {
                problems += "$FILE cannot be read as YAML; no exception applies: ${e.originalMessage}"
                return emptyList()
            }
        return when {
            root == null || root.isMissingNode || root.isNull -> emptyList()
            !root.isArray -> emptyList<ExceptionRule>().also { problems += "$FILE is not a list of rules; no exception applies" }
            else -> root.values().mapIndexedNotNull { index, node -> rule(node, index + 1, problems) }
        }
    }

    private fun rule(
        node: JsonNode,
        position: Int,
        problems: MutableList<String>,
    ): ExceptionRule? {
        fun skipped(trouble: String): ExceptionRule? = null.also { problems += "$FILE: rule $position $trouble; it is skipped" }

        if (!node.isObject) return skipped("is not a map of fields")
        val unknown = node.propertyNames().filterNot { it in FIELDS }
        if (unknown.isNotEmpty()) return skipped("has fields no rule has: ${unknown.joinToString()}")
        val reason =
            node[REASON]
                ?.takeIf { it.isString }
                ?.stringValue()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: return skipped("has no $REASON")
        val licenses = strings(node[LICENSES]) ?: return skipped("has no list of $LICENSES")
        val packages = strings(node[PACKAGES]) ?: return skipped("has no list of $PACKAGES")
        val components = node[COMPONENTS]?.let { strings(it) ?: return skipped("has $COMPONENTS that are not a list of names") }
        val badPackages = packages.filterNot { PACKAGE.matches(it) }
        if (badPackages.isNotEmpty()) {
            return skipped(
                "has packages that are not pkg:{type}/{namespace}/{name} without a version, with * at the end only: " +
                    badPackages.joinToString { "'$it'" },
            )
        }
        return ExceptionRule(reason, licenses.toSet(), packages, components?.toSet())
    }

    /** A non-empty list of non-blank strings, trimmed; anything else is null. */
    private fun strings(node: JsonNode?): List<String>? =
        node
            ?.takeIf { it.isArray && !it.isEmpty }
            ?.values()
            ?.takeIf { values -> values.all { it.isString && it.stringValue().isNotBlank() } }
            ?.map { it.stringValue().trim() }
}
