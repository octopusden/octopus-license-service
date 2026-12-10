// Pure: the assessment, the policy, the downloaded texts and the notices found are pushed in (design, Decision 1).
dependencies {
    api(project(":license-evaluation"))
    // The notices' model only; how they are found stays in that module.
    api(project(":license-notices"))

    testImplementation(platform("org.junit:junit-bom:${project.property("junit.version")}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
