## Purpose

Which libraries count. Applies to the scope each library gets before it is judged; the verdict on a counted library is unchanged.

## MODIFIED Requirements

### Requirement: Docker layers are not counted

The service SHALL drop every library of type `docker`, and every checksum-only file named 64 lowercase hexadecimal characters followed by `.tar` or named `layer.tar`, from the assessment: it SHALL NOT be counted, judged or added to any skipped total.

#### Scenario: Image layer

- **WHEN** the inventory holds `pkg:docker/sample/base@sha256__ab12`
- **THEN** the assessment does not list it and no skipped count includes it

#### Scenario: Layer of a docker save archive

- **WHEN** the inventory holds `generic://sha256:cd34…/3f1a…e9b0.tar`, whose file name is 64 hexadecimal characters and `.tar`
- **THEN** the assessment does not list it, no skipped count includes it, and it is not `UNIDENTIFIED`

#### Scenario: Layer in the older save format

- **WHEN** the inventory holds `generic://sha256:cd34…/layer.tar`
- **THEN** the assessment does not list it

#### Scenario: Other tar file

- **WHEN** the inventory holds `generic://sha256:cd34…/config-bundle.tar`, not ours
- **THEN** it is counted and its verdict is `UNIDENTIFIED`

### Requirement: OS packages are skipped and counted

The service SHALL skip every library of type `rpm`, `deb` or `alpine`, and every checksum-only file named as a file of a JDK when every released file it was found in also holds a JDK OS package (`rpm`, `deb` or `alpine` whose name after its last `/`, with or without a version, ignoring case, contains `jdk`, starts with `java-` and a digit, or has `jre` as a word between non-alphanumeric characters). A skipped library SHALL NOT be judged, it SHALL add one to the OS package total, and one to the skipped count of each released file it was found in.

#### Scenario: OS package in an image

- **WHEN** `pkg:rpm/openssl-libs@3.0.7` was found in the image `sample/portal:2.4.0-118`
- **THEN** it is not judged, the OS package total is 1 and the image's skipped count is 1

#### Scenario: OS package in two files

- **WHEN** an OS package was found in two released files
- **THEN** the OS package total counts it once and each file's skipped count counts it once

#### Scenario: JDK file next to the JDK's package

- **WHEN** `generic://sha256:ab12…/jrt-fs.jar` and `pkg:rpm/java-17-openjdk-headless@17.0.10` were both found in `sample-solution-1.4.tgz`
- **THEN** the JDK file is not judged, the OS package total is 2 and the tgz's skipped count is 2

#### Scenario: JDK file next to a JRE-only package

- **WHEN** `generic://sha256:ab12…/rt.jar` and `pkg:deb/temurin-17-jre@17.0.10` were both found in `sample-solution-1.4.tgz`
- **THEN** the JDK file is not judged

#### Scenario: JDK file next to a JDK package with a vendor namespace

- **WHEN** `generic://sha256:ab12…/rt.jar` and `pkg:rpm/amazon/java-17-amazon-corretto-headless@17.0.10` were both found in `sample-solution-1.4.tgz`
- **THEN** the JDK file is not judged

#### Scenario: JDK file next to a JDK package without a version

- **WHEN** `generic://sha256:ab12…/rt.jar` and `pkg:deb/debian/openjdk-17-jre-headless` were both found in `sample-solution-1.4.tgz`
- **THEN** the JDK file is not judged

#### Scenario: JDK file next to a package that only looks like Java

- **WHEN** `generic://sha256:ab12…/rt.jar` and `pkg:deb/java-common@0.75` or `pkg:deb/javascript-common@11` were both found in `sample-app-1.4.zip`, which holds no other OS package
- **THEN** the JDK file is counted

#### Scenario: JDK file without the JDK's package

- **WHEN** `generic://sha256:ab12…/jrt-fs.jar` was found in `sample-app-1.4.zip`, which holds no JDK OS package
- **THEN** it is counted and its verdict is `UNIDENTIFIED`

#### Scenario: JDK file in two files, one without the package

- **WHEN** `generic://sha256:ab12…/rt.jar` was found in an image holding `pkg:rpm/java-1.8.0-openjdk@1.8.0.402` and in a zip holding no JDK OS package
- **THEN** it is counted and its verdict is `UNIDENTIFIED`

#### Scenario: A file JavaFX brings

- **WHEN** `generic://sha256:ab12…/javafx-swt.jar` was found next to a JDK OS package
- **THEN** it is counted: `javafx-swt.jar` is not a JDK file name
