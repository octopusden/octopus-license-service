import groovy.json.JsonOutput

fun stringProperty(name: String): String = project.property(name) as String

// Overrides the plain-text default in the document header. The license registry is internal, so
// the publishing build supplies its link and the public copy keeps plain text.
val attributes =
    (findProperty("LICENSE_REGISTRY_URL") as String?)
        ?.takeIf { it.isNotBlank() }
        ?.let { mapOf("license-registry" to "$it[license registry]") }
        .orEmpty()

tasks.register<Exec>("publishToWiki") {
    description = "Publishes src/ to the Confluence page USER_GUIDE_WIKI_PAGE_ID with confluence-publisher."
    val registry = findProperty("docker.registry") ?: "docker.io"
    environment(
        mapOf(
            "ROOT_CONFLUENCE_URL" to stringProperty("WIKI_URL"),
            "SPACE_KEY" to (findProperty("WIKI_SPACE_KEY") ?: "RD"),
            "ANCESTOR_ID" to stringProperty("USER_GUIDE_WIKI_PAGE_ID"),
            "USERNAME" to stringProperty("WIKI_USERNAME"),
            "PASSWORD" to stringProperty("WIKI_PASSWORD"),
            "ATTRIBUTES" to JsonOutput.toJson(attributes),
        ),
    )
    // Credentials go in by name only, so they never appear on the command line.
    commandLine(
        "docker", "run", "--rm", "--network", "host",
        "-v", "${file("src").absolutePath}:/var/asciidoc-root-folder",
        "-e", "ROOT_CONFLUENCE_URL", "-e", "SPACE_KEY", "-e", "ANCESTOR_ID",
        "-e", "USERNAME", "-e", "PASSWORD", "-e", "ATTRIBUTES",
        "-e", "PUBLISHING_STRATEGY=REPLACE_ANCESTOR",
        "-e", "ORPHAN_REMOVAL_STRATEGY=KEEP_ORPHANS",
        "-e", "NOTIFY_WATCHERS=false",
        "-e", "SKIP_SSL_VERIFICATION=true",
        "-e", "MAX_REQUESTS_PER_SECOND=10",
        "$registry/confluencepublisher/confluence-publisher:0.14.0",
    )
}
