package org.octopusden.octopus.license.evaluation.impl

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource
import org.octopusden.octopus.license.evaluation.IMAGE
import org.octopusden.octopus.license.evaluation.ZIP
import org.octopusden.octopus.license.evaluation.image
import org.octopusden.octopus.license.evaluation.library
import org.octopusden.octopus.license.evaluation.zip
import org.octopusden.octopus.license.inventory.model.Evidence
import org.octopusden.octopus.license.inventory.model.FoundLibrary

class PackageScopeTest {
    private val scope = PackageScope(listOf(zip, image), emptyList())

    @Test
    @DisplayName("an image layer is dropped, wherever it was found (D3.1)")
    fun imageLayer() {
        assertEquals(Scope.IMAGE_LAYER, scope.of(library("pkg:docker/sample/base@sha256__ab12", foundIn = setOf(IMAGE))))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["3f1a2b3c4d5e6f708192a3b4c5d6e7f8091a2b3c4d5e6f708192a3b4c5d6e7f8.tar", "layer.tar"])
    @DisplayName("a layer of a docker save archive, packed in a zip, is dropped as an image layer")
    fun savedImageLayer(fileName: String) {
        assertEquals(Scope.IMAGE_LAYER, scope.of(library("generic://sha256:${"cd".repeat(32)}/$fileName", foundIn = setOf(ZIP))))
    }

    @Test
    @DisplayName("a tar not named as a layer is counted")
    fun otherTar() {
        assertEquals(Scope.COUNTED, scope.of(library("generic://sha256:${"cd".repeat(32)}/config-bundle.tar", foundIn = setOf(ZIP))))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["pkg:rpm/openssl-libs@3.0.7", "pkg:deb/libc6@2.36", "pkg:alpine/musl@1.2.4"])
    @DisplayName("an rpm, deb or alpine package is an OS package, in an image or not (D3.2)")
    fun osPackage(id: String) {
        assertEquals(Scope.OS_PACKAGE, scope.of(library(id, foundIn = setOf(IMAGE))))
        assertEquals(Scope.OS_PACKAGE, scope.of(library(id, foundIn = setOf(ZIP))))
    }

    @Test
    @DisplayName("a Python package found only in images is base-image Python (D3.3)")
    fun baseImagePython() {
        assertEquals(Scope.BASE_IMAGE_PYTHON, scope.of(library("pkg:pypi/requests@2.31.0", foundIn = setOf(IMAGE))))
    }

    @Test
    @DisplayName("a Python package found in an image and in a zip, or only in a zip, is counted (D3.3)")
    fun countedPython() {
        assertEquals(Scope.COUNTED, scope.of(library("pkg:pypi/attrs@23.2.0", foundIn = setOf(IMAGE, ZIP))))
        assertEquals(Scope.COUNTED, scope.of(library("pkg:pypi/attrs@23.2.0", foundIn = setOf(ZIP))))
    }

    @Test
    @DisplayName("a Python package found in no file is counted: only one found in images, and nowhere else, is base-image Python (D3.3)")
    fun pythonFoundNowhere() {
        assertEquals(Scope.COUNTED, scope.of(library("pkg:pypi/attrs@23.2.0", foundIn = emptySet())))
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = Evidence::class, names = ["SBOM", "BUILD_RECORD"])
    @DisplayName(
        "a Python package only in images that the build itself declared is counted: it is the application's, not the base image's (D3.3)",
    )
    fun declaredPythonInImage(declaredBy: Evidence) {
        assertEquals(
            Scope.COUNTED,
            scope.of(library("pkg:pypi/requests@2.31.0", foundIn = setOf(IMAGE), evidence = setOf(Evidence.BINARY_SCAN, declaredBy))),
        )
        assertEquals(Scope.COUNTED, scope.of(library("pkg:pypi/requests@2.31.0", foundIn = setOf(IMAGE), evidence = setOf(declaredBy))))
    }

    private fun jdkFile(
        fileName: String,
        vararg foundIn: String,
    ) = library("generic://sha256:${"ef".repeat(32)}/$fileName", foundIn = foundIn.toSet())

    private fun scopeWith(vararg libraries: FoundLibrary) = PackageScope(listOf(zip, image), libraries.toList())

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "pkg:rpm/java-17-openjdk-headless@17.0.10",
            "pkg:deb/openjdk-17-jre-headless@17.0.10",
            "pkg:alpine/openjdk17-jre@17.0.10",
            "pkg:rpm/Java-11-OpenJDK@11.0.22",
            "pkg:rpm/jdk-17@17.0.10",
            "pkg:deb/temurin-17-jre@17.0.10",
            "pkg:deb/default-jre-headless@2:1.17-74",
            "pkg:rpm/java-17-amazon-corretto-headless@17.0.10",
            "pkg:rpm/amazon/java-17-amazon-corretto-headless@17.0.10",
            "pkg:deb/debian/temurin-17-jre@17.0.10",
            "pkg:deb/debian/openjdk-17-jre-headless",
            "pkg:deb/debian/openjdk-17-jre-headless?arch=amd64",
        ],
    )
    @DisplayName("a JDK file found only in files holding a JDK OS package is an OS package")
    fun jdkFileWithPackage(jdkPackage: String) {
        val file = jdkFile("jrt-fs.jar", ZIP)

        assertEquals(Scope.OS_PACKAGE, scopeWith(file, library(jdkPackage, foundIn = setOf(ZIP))).of(file))
    }

    @Test
    @DisplayName("a JDK file in a file with no JDK OS package is counted: a JDK the component bundles itself stays visible")
    fun jdkFileWithoutPackage() {
        val file = jdkFile("jrt-fs.jar", ZIP)

        assertEquals(Scope.COUNTED, scopeWith(file, library("pkg:rpm/openssl-libs@3.0.7", foundIn = setOf(ZIP))).of(file))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = ["pkg:deb/javascript-common@11", "pkg:deb/libjreen-qt5-1@1.2.1", "pkg:deb/java-common@0.75", "pkg:deb/java-wrappers@0.4"],
    )
    @DisplayName(
        "a package named with java or jre only inside a word, or java- without a version, holds no JDK: a JDK file next to it is counted",
    )
    fun jdkFileNextToLookalike(lookalike: String) {
        val file = jdkFile("rt.jar", ZIP)

        assertEquals(Scope.COUNTED, scopeWith(file, library(lookalike, foundIn = setOf(ZIP))).of(file))
    }

    @Test
    @DisplayName("a JDK file in two files, only one holding a JDK OS package, is counted")
    fun jdkFileInOneFileWithoutPackage() {
        val file = jdkFile("rt.jar", IMAGE, ZIP)

        assertEquals(Scope.COUNTED, scopeWith(file, library("pkg:rpm/java-1.8.0-openjdk@1.8.0.402", foundIn = setOf(IMAGE))).of(file))
    }

    @Test
    @DisplayName("a JDK file found in no file is counted")
    fun jdkFileFoundNowhere() {
        val file = jdkFile("jrt-fs.jar")

        assertEquals(Scope.COUNTED, scopeWith(file, library("pkg:rpm/java-17-openjdk-headless@17.0.10", foundIn = setOf(ZIP))).of(file))
    }

    @Test
    @DisplayName("javafx-swt.jar is not a JDK file: JavaFX does not come with an OpenJDK package")
    fun javafxIsNotJdk() {
        val file = jdkFile("javafx-swt.jar", ZIP)

        assertEquals(Scope.COUNTED, scopeWith(file, library("pkg:rpm/java-17-openjdk@17.0.10", foundIn = setOf(ZIP))).of(file))
    }

    @Test
    @DisplayName("a library Xray named after a JDK file is not affected: only a checksum-only file goes with the package")
    fun namedJdkFileNotAffected() {
        val named = library("pkg:maven/org.example/rt@1.0", foundIn = setOf(ZIP))

        assertEquals(Scope.COUNTED, scopeWith(named, library("pkg:rpm/java-17-openjdk@17.0.10", foundIn = setOf(ZIP))).of(named))
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "pkg:maven/org.springframework/spring-core@6.1.4",
            "pkg:npm/left-pad@1.3.0",
            "pkg:golang/golang.org/x/net@0.20.0",
            "pkg:pub/http@1.2.0",
            "generic://sha256:cdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcdcd/vendor-blob.so",
        ],
    )
    @DisplayName("any other package is counted, in an image or not (D3.4)")
    fun counted(id: String) {
        assertEquals(Scope.COUNTED, scope.of(library(id, foundIn = setOf(IMAGE))))
    }
}
