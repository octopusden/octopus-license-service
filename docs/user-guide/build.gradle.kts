import groovy.json.JsonOutput

fun optionalProperty(name: String): String? = (project.findProperty(name) as String?)?.takeIf { it.isNotBlank() }

// Each attribute overrides the default set in the document header. The license registry is
// internal, so its link comes from the publishing build and the public copy keeps plain text.
val attributes =
    buildMap {
        optionalProperty("licenseRegistryUrl")?.let { put("license-registry", "$it[license registry]") }
    }

tasks.register<Exec>("publishToWiki") {
    description = "Publishes src/ to the Confluence page wikiPageId with confluence-publisher."
    val source = file("src")
    val image = "${optionalProperty("docker.registry") ?: "docker.io"}/confluencepublisher/confluence-publisher:0.14.0"
    doFirst {
        val missing = listOf("wikiUrl", "wikiPageId", "wikiUsername", "wikiPassword").filter { optionalProperty(it) == null }
        check(missing.isEmpty()) { "Missing Gradle properties: ${missing.joinToString()}" }
        environment(
            mapOf(
                "ROOT_CONFLUENCE_URL" to optionalProperty("wikiUrl"),
                "SPACE_KEY" to (optionalProperty("wikiSpaceKey") ?: "RD"),
                "ANCESTOR_ID" to optionalProperty("wikiPageId"),
                "USERNAME" to optionalProperty("wikiUsername"),
                "PASSWORD" to optionalProperty("wikiPassword"),
                "ATTRIBUTES" to JsonOutput.toJson(attributes),
            ),
        )
    }
    // Credentials go in by name only, so they never appear on the command line.
    commandLine(
        "docker", "run", "--rm", "--network", "host",
        "-v", "${source.absolutePath}:/var/asciidoc-root-folder",
        "-e", "ROOT_CONFLUENCE_URL", "-e", "SPACE_KEY", "-e", "ANCESTOR_ID",
        "-e", "USERNAME", "-e", "PASSWORD", "-e", "ATTRIBUTES",
        "-e", "PUBLISHING_STRATEGY=REPLACE_ANCESTOR",
        "-e", "ORPHAN_REMOVAL_STRATEGY=KEEP_ORPHANS",
        "-e", "NOTIFY_WATCHERS=false",
        "-e", "SKIP_SSL_VERIFICATION=true",
        "-e", "MAX_REQUESTS_PER_SECOND=10",
        image,
    )
}
