package org.octopusden.octopus.license.policy.model

import org.octopusden.releng.versions.NumericVersionFactory

/**
 * What the license registry allows at one [commit], and the verdict on one named library. Pure: it
 * is read once (see `LicensePolicySource`) and asked many times.
 *
 * Every name is looked up as written, as the license plugins do, then ignoring case when that finds
 * nothing, a deliberate difference from the plugins (D5).
 *
 * @param problems registry entries skipped because they could not be read; the rest of the policy
 * holds without them (D4).
 * @param copyrightLicenses the licenses whose libraries' copyright holders ship with the license text.
 * @param noticeFileLicenses the licenses whose libraries' `NOTICE` files ship.
 */
class LicensePolicy internal constructor(
    val commit: String,
    val problems: List<String>,
    private val whitelist: Set<String>,
    hidden: Set<String>,
    private val canonicalNames: NameLookup<String>,
    private val overrides: List<OverrideRule>,
    private val texts: NameLookup<LicenseText>,
    private val versionFactory: NumericVersionFactory,
    copyrightLicenses: Set<String>,
    noticeFileLicenses: Set<String>,
    private val exceptions: List<ExceptionRule> = emptyList(),
) {
    private val allowed = (whitelist + hidden).map { canonical(it) }.toSet()
    private val copyright = copyrightLicenses.map { canonical(it) }.toSet()
    private val noticeFile = noticeFileLicenses.map { canonical(it) }.toSet()

    /** Whether `licenses-copyright.txt` names any license; false is the state before rollout (D11). */
    val copyrightRequired: Boolean get() = copyright.isNotEmpty()

    /** Whether `licenses-notice-file.txt` names any license; false is the state before rollout (D11). */
    val noticeFileRequired: Boolean get() = noticeFile.isNotEmpty()

    /**
     * The licenses the license files can list, whitelisted or named by an exception, by canonical
     * name, that have neither a registry text nor a URL.
     */
    val licensesWithoutText: List<String> =
        (whitelist + exceptions.flatMap { it.licenses })
            .map { canonical(it) }
            .distinct()
            .filter { text(it) == null }
            .sorted()

    /**
     * @param licenses as the library was found with them, in any spelling.
     * @param coordinates what an override and an exception are matched on; none, and neither applies.
     * @param component the component the library is shipped in; none, and only an exception for
     * every component applies.
     */
    fun judge(
        licenses: Set<String>,
        coordinates: PackageCoordinates? = null,
        component: String? = null,
    ): Judgement {
        val override = coordinates?.let { overrideFor(it) }
        val names =
            (override?.licenses ?: licenses)
                .map { canonical(it.trim()) }
                .filterNot { it.lowercase() in UNKNOWN_MARKERS }
                .distinct()
                .sorted()
        val verdict =
            when {
                names.isEmpty() -> LicenseVerdict.UNKNOWN
                names.any { it in allowed } -> LicenseVerdict.ALLOWED
                else -> LicenseVerdict.NOT_ALLOWED
            }
        val exception = coordinates?.takeIf { verdict == LicenseVerdict.NOT_ALLOWED }?.let { exceptionFor(names, it, component) }
        return if (exception != null) {
            Judgement(LicenseVerdict.ALLOWED, names, overridden = override != null, exception = exception.reason)
        } else {
            Judgement(verdict, names, overridden = override != null)
        }
    }

    fun text(license: String): LicenseText? = texts[canonical(license.trim())]

    fun requiresCopyright(license: String): Boolean = canonical(license.trim()) in copyright

    fun requiresNoticeFile(license: String): Boolean = canonical(license.trim()) in noticeFile

    /** The greatest matching key wins: the plugin applies every match in sorted order, the last one last (D5). */
    private fun overrideFor(coordinates: PackageCoordinates): OverrideRule? {
        val numericVersion by lazy { runCatching { versionFactory.create(coordinates.version) }.getOrNull() }
        return overrides.filter { it.matches(coordinates) { numericVersion } }.maxByOrNull { it.key }
    }

    private fun exceptionFor(
        names: List<String>,
        coordinates: PackageCoordinates,
        component: String?,
    ): ExceptionRule? =
        exceptions.firstOrNull { rule ->
            rule.appliesTo(component, coordinates) && rule.licenses.any { canonical(it.trim()) in names }
        }

    private fun canonical(name: String) = canonicalNames[name] ?: name

    private companion object {
        val UNKNOWN_MARKERS = setOf("", "unknown", "unknown license")
    }
}
