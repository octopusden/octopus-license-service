// Reads Artifactory only, over the JDK's HTTP client; its decisions are pure (design, Decision 1).
// The evaluation brings the inventory's and the policy's models with it.
dependencies {
    api(project(":license-evaluation"))
    implementation("org.apache.commons:commons-compress:${project.property("commons-compress.version")}")

    testImplementation(platform("org.junit:junit-bom:${project.property("junit.version")}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
