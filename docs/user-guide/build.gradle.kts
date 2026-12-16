import groovy.json.JsonOutput
import org.sahli.asciidoc.confluence.publisher.cli.AsciidocConfluencePublisherCommandLineClient

buildscript {
    repositories {
        mavenCentral()
    }
    dependencies {
        classpath("org.sahli.asciidoc.confluence.publisher:asciidoc-confluence-publisher-cli:0.14.0")
    }
}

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

val convertOnly = (findProperty("convertOnly") as String?).toBoolean()

tasks.register("publishToWiki") {
    description = "Publishes src/ as a child page of the Confluence page USER_GUIDE_WIKI_PAGE_ID with confluence-publisher. " +
        "-PconvertOnly=true converts the guide without contacting Confluence."
    val sourceFolder = file("src").absolutePath
    val nativeLibraryFolder = layout.buildDirectory.dir("tmp/jffi").get().asFile
    doLast {
        // JRuby, which the converter runs on, otherwise unpacks its native library into the working directory.
        nativeLibraryFolder.mkdirs()
        System.setProperty("jffi.extract.dir", nativeLibraryFolder.absolutePath)
        // Called inside this JVM, not through the publisher's Docker image or CLI: both take the password as
        // a process argument, which other processes on the agent can read.
        // APPEND_TO_ANCESTOR, because REPLACE_ANCESTOR deletes every attachment of the given page that the
        // guide doesn't have. The child page belongs to the publisher, so that cleanup only touches the guide.
        AsciidocConfluencePublisherCommandLineClient.main(
            arrayOf(
                "asciidocRootFolder=$sourceFolder",
                "rootConfluenceUrl=${stringProperty("WIKI_URL")}",
                "spaceKey=${findProperty("WIKI_SPACE_KEY") ?: "RD"}",
                "ancestorId=${stringProperty("USER_GUIDE_WIKI_PAGE_ID")}",
                "username=${environmentVariable("WIKI_USERNAME")}",
                "password=${environmentVariable("WIKI_PASSWORD")}",
                "attributes=${JsonOutput.toJson(attributes)}",
                "publishingStrategy=APPEND_TO_ANCESTOR",
                "orphanRemovalStrategy=KEEP_ORPHANS",
                "notifyWatchers=false",
                "skipSslVerification=true",
                "maxRequestsPerSecond=10",
                "convertOnly=$convertOnly",
            ),
        )
    }
}
