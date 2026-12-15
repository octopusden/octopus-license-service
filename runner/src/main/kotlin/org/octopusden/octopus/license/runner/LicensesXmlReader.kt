package org.octopusden.octopus.license.runner

import org.w3c.dom.Element
import org.xml.sax.SAXException
import java.io.ByteArrayInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/** @param licenses empty when the service found none: `licenses.xml` then holds only a comment. */
internal data class ListedLibrary(
    val groupId: String,
    val artifactId: String,
    val version: String?,
    val licenses: List<String>,
)

/** The libraries one released file ships, as its `licenses.xml` lists them. */
internal data class FileLibraries(
    val file: String,
    val libraries: List<ListedLibrary>,
)

/** Reads the `licenses.xml` the service writes into each released file's folder. */
internal object LicensesXmlReader {
    /** @throws IllegalArgumentException for a document that is not XML or has a DTD. */
    fun read(xml: ByteArray): List<ListedLibrary> {
        val document =
            try {
                factory().newDocumentBuilder().parse(ByteArrayInputStream(xml))
            } catch (e: SAXException) {
                throw IllegalArgumentException("Not a licenses.xml this runner reads: ${e.message}", e)
            }
        return document.getElementsByTagName("dependency").elements().map { dependency ->
            ListedLibrary(
                dependency.text("groupId").orEmpty(),
                dependency.text("artifactId").orEmpty(),
                dependency.text("version"),
                dependency.getElementsByTagName("license").elements().mapNotNull { it.text("name") },
            )
        }
    }

    private fun factory() =
        DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            isXIncludeAware = false
            isExpandEntityReferences = false
        }

    private fun org.w3c.dom.NodeList.elements() = (0 until length).map { item(it) as Element }

    private fun Element.text(tag: String) =
        getElementsByTagName(tag)
            .elements()
            .firstOrNull { it.parentNode == this }
            ?.textContent
            ?.trim()
}
