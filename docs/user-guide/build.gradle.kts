import org.sahli.asciidoc.confluence.publisher.client.ConfluencePublisher
import org.sahli.asciidoc.confluence.publisher.client.OrphanRemovalStrategy
import org.sahli.asciidoc.confluence.publisher.client.PublishingStrategy
import org.sahli.asciidoc.confluence.publisher.client.http.ConfluenceAttachment
import org.sahli.asciidoc.confluence.publisher.client.http.ConfluenceRestClient
import org.sahli.asciidoc.confluence.publisher.converter.AsciidocConfluenceConverter
import org.sahli.asciidoc.confluence.publisher.converter.FolderBasedAsciidocPagesStructureProvider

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

fun optionalProperty(name: String): String? = (findProperty(name) as String?)?.takeIf { it.isNotBlank() }

// Override the plain-text defaults in the document header. These pages are internal, so the
// publishing build supplies their links and the public copy keeps plain text.
val attributes =
    buildMap<String, String> {
        optionalProperty("LICENSE_REGISTRY_URL")?.let { put("license-registry", "$it[license registry]") }
        optionalProperty("THIRD_PARTY_TRUSTED_LIST_WIKI_PAGE_ID")?.let { pageId ->
            val url = "${stringProperty("WIKI_URL")}/pages/viewpage.action?pageId=$pageId"
            put("trusted-list", "$url[Trusted List and Block List of ThirdParty Licenses]")
        }
    }

val SKIP_SSL_VERIFICATION = true
val USE_SYSTEM_PROPERTIES = false
val MAX_REQUESTS_PER_SECOND = 10.0

val convertOnly = (findProperty("convertOnly") as String?).toBoolean()

/**
 * REPLACE_ANCESTOR deletes every attachment of the page that the guide doesn't have, so people's own
 * attachments would go with each publish. The publisher lists attachments only for that cleanup.
 */
class AttachmentKeepingClient(
    wikiUrl: String,
    username: String,
    password: String,
) : ConfluenceRestClient(wikiUrl, SKIP_SSL_VERIFICATION, USE_SYSTEM_PROPERTIES, MAX_REQUESTS_PER_SECOND, username, password) {
    override fun getAttachments(contentId: String): List<ConfluenceAttachment> = emptyList()
}

tasks.register("publishToWiki") {
    description = "Replaces the content and title of the Confluence page OCTOPUS_LICENSE_SERVICE_WIKI_PAGE_ID with the guide in src/. " +
        "-PconvertOnly=true converts the guide without contacting Confluence."
    val sourceFolder = file("src").toPath()
    val convertedFolder = layout.buildDirectory.dir("confluence").get().asFile
    val nativeLibraryFolder = layout.buildDirectory.dir("tmp/jffi").get().asFile
    doLast {
        // JRuby, which the converter runs on, otherwise unpacks its native library into the working directory.
        nativeLibraryFolder.mkdirs()
        System.setProperty("jffi.extract.dir", nativeLibraryFolder.absolutePath)
        convertedFolder.deleteRecursively()
        convertedFolder.mkdirs()

        val wikiUrl = stringProperty("WIKI_URL")
        val pageId = stringProperty("OCTOPUS_LICENSE_SERVICE_WIKI_PAGE_ID")
        val username = environmentVariable("WIKI_USERNAME")
        val password = environmentVariable("WIKI_PASSWORD")
        val spaceKey = findProperty("WIKI_SPACE_KEY") as String? ?: "RD"
        val guide =
            AsciidocConfluenceConverter(spaceKey, pageId).convert(
                FolderBasedAsciidocPagesStructureProvider(sourceFolder, Charsets.UTF_8),
                convertedFolder.toPath(),
                attributes,
            )
        val title = guide.pages.single().title
        if (convertOnly) {
            println("Converted \"$title\", not published (convertOnly)")
            return@doLast
        }
        // Called inside this JVM, not through the publisher's Docker image or CLI: both take the password as
        // a process argument, which other processes on the agent can read.
        ConfluencePublisher(
            guide,
            PublishingStrategy.REPLACE_ANCESTOR,
            OrphanRemovalStrategy.KEEP_ORPHANS,
            AttachmentKeepingClient(wikiUrl, username, password),
            null,
            null,
            false,
        ).publish()
        println("Page $pageId is up to date: \"$title\"")
    }
}
