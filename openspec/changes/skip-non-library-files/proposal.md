## Why

Some files Xray reports by checksum are not libraries at all, so no license decision applies to them, yet each becomes an `UNIDENTIFIED` violation.

In the run over every external component, 325 of the 931 unidentified rows (component × file) were such files:

- **Docker image layers** (229 rows). A solution distribution bundles its images as `images.tar`, a docker save archive. Xray lists each layer as `<sha256>.tar`, and a layer in which it recognised nothing stays as a nameless file. What Xray did recognise inside the layers is already listed on its own. The layers of a released docker image are already left out (`IMAGE_LAYER`); these slip through because they arrive inside a zip or tgz as generic files.
- **Files of the operating system's JDK** (96 rows). An image installs OpenJDK from an rpm, which is already set aside as an operating-system package. The JDK's own files (`jrt-fs.jar`, a Java 8 JRE's `rt.jar`, `jce.jar`…) then come back as unidentified, though they are part of that package.

## What Changes

- **Layers of a docker save archive are not packages.** A checksum-only file named 64 hexadecimal characters followed by `.tar`, or named `layer.tar`, gets the `IMAGE_LAYER` scope: counted nowhere, as the layers of a released image are. Checksum naming skips them, saving one Artifactory search per layer.
- **JDK files go with the JDK's package.** A checksum-only file whose name is one of a fixed list of JDK file names gets the `OS_PACKAGE` scope (skipped and counted) when a JDK operating-system package (`rpm`, `deb` or `alpine` whose name, without an rpm vendor namespace, contains `jdk`, starts with `java-` and a digit, or has `jre` as a word between non-alphanumeric characters) was found in every released file the JDK file was found in.
- **A JDK file name alone is never enough.** Without a JDK operating-system package next to it, a JDK file stays unidentified: a JDK that a component unpacks itself would otherwise vanish from the report, and its owners declare it instead.

## Affected areas

- `engine/evaluation`: `PackageScope`, which already decides `IMAGE_LAYER` and `OS_PACKAGE`.
- `engine/inventory`: `ChecksumNamer` skips layer names.
- Behavior change for consumers: these files leave the violations, the counts and the license files. Reports show fewer `UNIDENTIFIED` libraries; OS-package counts grow by the JDK files.

## Out of scope

- What Xray found inside the layers (jars, rpm packages): judged as today.
- A JDK bundled without an operating-system package: stays unidentified, to be declared by its build in an SBOM.
- Other operating-system files Xray reports by checksum (the jars of a Maven installation in an image): a later rule, if the same evidence holds for them.
