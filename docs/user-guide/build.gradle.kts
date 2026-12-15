import groovy.json.JsonOutput

fun stringProperty(name: String): String = project.property(name) as String

fun environmentVariable(name: String): String =
    providers.environmentVariable(name).orNull ?: error("Environment variable $name is not set")

// Overrides the plain-text default in the document header. The license registry is internal, so
// the publishing build supplies its link and the public copy keeps plain text.
val attributes =
    (findProperty("LICENSE_REGISTRY_URL") as String?)
        ?.takeIf { it.isNotBlank() }
        ?.let { mapOf("license-registry" to "$it[license registry]") }
        .orEmpty()

tasks.register<Exec>("publishToWiki") {
    description = "Publishes src/ as a child page of the Confluence page USER_GUIDE_WIKI_PAGE_ID with confluence-publisher."
    val registry = findProperty("docker.registry") ?: "docker.io"
    // Read when the task runs, so a dry run checks this build without any wiki settings.
    doFirst {
        environment(
            mapOf(
                "ROOT_CONFLUENCE_URL" to stringProperty("WIKI_URL"),
                "SPACE_KEY" to (findProperty("WIKI_SPACE_KEY") ?: "RD"),
                "ANCESTOR_ID" to stringProperty("USER_GUIDE_WIKI_PAGE_ID"),
                "USERNAME" to environmentVariable("WIKI_USERNAME"),
                "PASSWORD" to environmentVariable("WIKI_PASSWORD"),
                "ATTRIBUTES" to JsonOutput.toJson(attributes),
            ),
        )
    }
    // Credentials go in by name only, so they never appear on the command line.
    // APPEND_TO_ANCESTOR, because REPLACE_ANCESTOR deletes every attachment of the given page that the
    // guide doesn't have. The child page belongs to the publisher, so that cleanup only touches the guide.
    commandLine(
        "docker", "run", "--rm", "--network", "host",
        "-v", "${file("src").absolutePath}:/var/asciidoc-root-folder",
        "-e", "ROOT_CONFLUENCE_URL", "-e", "SPACE_KEY", "-e", "ANCESTOR_ID",
        "-e", "USERNAME", "-e", "PASSWORD", "-e", "ATTRIBUTES",
        "-e", "PUBLISHING_STRATEGY=APPEND_TO_ANCESTOR",
        "-e", "ORPHAN_REMOVAL_STRATEGY=KEEP_ORPHANS",
        "-e", "NOTIFY_WATCHERS=false",
        "-e", "SKIP_SSL_VERIFICATION=true",
        "-e", "MAX_REQUESTS_PER_SECOND=10",
        "$registry/confluencepublisher/confluence-publisher:0.14.0",
    )
}
