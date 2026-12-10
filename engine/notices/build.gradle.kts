// Reads Artifactory only, over the JDK's HTTP client; its decisions are pure (design, Decision 1).
// The evaluation brings the inventory's and the policy's models with it.
dependencies {
    api(project(":license-evaluation"))
    implementation("org.apache.commons:commons-compress:${project.property("commons-compress.version")}")

    testImplementation(platform("org.junit:junit-bom:${project.property("junit.version")}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// The parity check against a prototype run (design, Decision 14): real Artifactory, so never part of `check`.
val parityTest by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[parityTest.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
configurations[parityTest.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())
// It counts the reads through the module's own reader, which is internal.
kotlin.target.compilations
    .getByName("parityTest")
    .associateWith(kotlin.target.compilations.getByName("main"))
tasks.register<Test>("parityTest") {
    description = "Compares the copyright notices found with a prototype run; needs Artifactory, see PrototypeParityTest."
    group = "verification"
    testClassesDirs = parityTest.output.classesDirs
    classpath = parityTest.runtimeClasspath
    useJUnitPlatform()
    outputs.upToDateWhen { false }
    // The environment it reads is passed through as is; nothing here holds a token.
    testLogging.showStandardStreams = true
}
// Kover would otherwise run every Test task, this one included, to build its coverage report.
extensions.configure<kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension> {
    currentProject {
        instrumentation {
            disabledForTestTasks.add("parityTest")
        }
    }
}
