## Purpose

Which checksum-only files are ours, and how the scan names them. Applies to files Xray knew only by checksum; named packages are governed by the ownership rules of `recognise-own-packages`, restated here unchanged.

## MODIFIED Requirements

### Requirement: Each library records whether it is ours

The service SHALL mark a library as ours when any of these holds, and SHALL NOT mark any other library as ours:

- its id is a Maven id whose group starts with an internal group;
- its id is a checksum-only id and:
  - its file name starts with an internal group followed by `.`; or
  - a copy of its sha256 is stored in a repository whose name matches one of our repository patterns, in the main or the cold Artifactory, and no copy of it names it by a Maven layout; or
  - its name without `.jar` is, or starts with followed by `-`, `<artifactId>-<version>` of a module of an internal group in a build read for the same component version, or of a file stored in one of our repositories at a path ending in `{artifactId}/{version}` under an internal group, when every Artifactory was asked and none stores its sha256; or
  - its file name ends with `.apk`; or
  - its file name is `classes.jar` and every released file it was found in is an `.aar`;
- its package type has internal names configured and its name starts with one of them, followed by the end of the name, `.`, `:` or `/`;
- it is a Go module whose path starts with `./` or `../`, or whose first path element contains no `.`, unless it is `std` or `stdlib`;
- it is a Maven id whose group contains no `.` and equals the group or the artifact of a module of a build read for the same component version.

A checksum-only file renamed to Maven coordinates SHALL be marked by its new id.

#### Scenario: Checksum-only file stored in a repository matching a pattern

- **WHEN** the repository patterns are `rnd-*-local` and `rnd-*-cold-cache`, and a checksum-only file has a copy in `rnd-maven-release-cold-cache` at a path that is not `{artifactId}/{version}` of its name
- **THEN** it is ours and it is not renamed

#### Scenario: Copy of ours in a Maven layout

- **WHEN** a checksum-only file has its sha256 stored in `rnd-releases-local` at `org/example/parser/1.2/parser-1.2.jar`, `org.example` being an internal group
- **THEN** it is `pkg:maven/org.example/parser@1.2`, ours by its group

#### Scenario: Vendor jar stored by checksum in our repository

- **WHEN** a checksum-only file has its sha256 stored in `rnd-releases-local` at `com/vendor/hsm-provider/7.4/hsm-provider-7.4.jar`, `com.vendor` not being an internal group
- **THEN** it is `pkg:maven/com.vendor/hsm-provider@7.4`, not ours

#### Scenario: Old prefix setting

- **WHEN** only `own-repository-prefixes` is set, to `rnd-`, and a checksum-only file has a copy in `rnd-releases-local`
- **THEN** it is ours, as the pattern `rnd-*local`

#### Scenario: Repository not matching

- **WHEN** the repository patterns are `rnd-*-local` and a checksum-only file's only copy is in `rnd-maven-remote-cache`
- **THEN** it is not ours by that copy

#### Scenario: Jar of a module of the same build

- **WHEN** a build read for the component version has the module `org.example.portal:portal-core:2.4.0`, `org.example` is an internal group, and a checksum-only file is named `portal-core-2.4.0.jar`
- **THEN** when no Artifactory stores its checksum, it is ours, and no name search runs for it

#### Scenario: Outside jar starting with one of our modules

- **WHEN** a build read has the module `org.example.portal:junit:4.13`, and a checksum-only file named `junit-4.13-beta-1.jar` has its sha256 stored at `junit/junit/4.13-beta-1/junit-4.13-beta-1.jar` in a remote cache
- **THEN** it is `pkg:maven/junit/junit@4.13-beta-1`, not ours

#### Scenario: Jar with a classifier

- **WHEN** the same module and a checksum-only file named `portal-core-2.4.0-plain.jar`
- **THEN** it is ours

#### Scenario: Other version of a module

- **WHEN** the same module and a checksum-only file named `portal-core-2.3.9.jar`, with no stored file of that name and version
- **THEN** it is not ours

#### Scenario: Module of a third-party group

- **WHEN** a build read has the module `org.thirdparty:widget:1.0`, not of an internal group, and a checksum-only file is named `widget-1.0.jar`
- **THEN** it is not ours by that module

#### Scenario: Jar named after a file stored in our repository

- **WHEN** a checksum-only file is named `portal-core-2.4.0.jar`, no build read has that module, and `rnd-releases-local` stores `org/example/portal/portal-core/2.4.0/portal-core-2.4.0.pom`
- **THEN** it is ours

#### Scenario: Vendor jar stored in our repository

- **WHEN** a checksum-only file is named `hsm-provider-7.4.jar` and `rnd-releases-local` stores `com/vendor/hsm-provider/7.4/hsm-provider-7.4.jar`, `com.vendor` not being an internal group
- **THEN** it is not ours by that stored file

#### Scenario: Our app

- **WHEN** a checksum-only file is named `wallet-app-release.apk`
- **THEN** it is ours

#### Scenario: Compiled code of our released SDK

- **WHEN** a checksum-only file named `classes.jar` was found only in the released `org.example.sdk:sample-sdk:aar`
- **THEN** it is ours

#### Scenario: Compiled code inside a zip

- **WHEN** a checksum-only file named `classes.jar` was found in a released zip
- **THEN** it is not ours by its name

### Requirement: Checksum-only files are named by a Maven copy

After reading every file, the service SHALL look up each package Xray knows only by checksum, first match wins:

1. a file name of 64 lowercase hexadecimal characters followed by `.tar`, or `layer.tar`, is not looked up;
2. a file name starting with an internal group followed by `.` is ours and not looked up;
3. every stored file with its sha256 in the main Artifactory, in the order it answers; when there is none and a cold Artifactory is configured, every stored file with its sha256 there;
4. when every Artifactory was asked and none stores its sha256, a file named after a module of an internal group in a build read is ours;
5. when every Artifactory was asked, none stores its sha256 and no module names it, one search for stored files named after it, kept only in our repositories under an internal group.

When a copy's path ends in `{artifact}/{version}` and its name starts with `{artifact}-{version}`, in any repository, the package SHALL become `pkg:maven/{group}/{artifact}@{version}`, with evidence `CHECKSUM_MATCH` added, without the licenses found for the unnamed file, merged with a package of that id if one exists. When copies give ids of an internal group and of another group, the id of the other group SHALL be taken. Otherwise, a copy in a repository matching one of our repository patterns SHALL make it ours, unrenamed.

#### Scenario: Copies under our group and under another

- **WHEN** the sha256 is stored at `org/example/vendor/hsm/7.4/hsm-7.4.jar` in our repository and at `com/vendor/hsm/7.4/hsm-7.4.jar` in a remote cache, in that order
- **THEN** the package is `pkg:maven/com.vendor/hsm@7.4`, not ours

#### Scenario: Renamed copy of a Maven Central jar

- **WHEN** Xray reports `generic://sha256:ab12…/io.netty.netty-common-4.1.107.Final.jar` and that sha256 is stored at `io/netty/netty-common/4.1.107.Final/netty-common-4.1.107.Final.jar`
- **THEN** the package is `pkg:maven/io.netty/netty-common@4.1.107.Final` with evidence `BINARY_SCAN` and `CHECKSUM_MATCH`

#### Scenario: Image layer

- **WHEN** the unnamed file is `3f1a…e9b0.tar`, 64 hexadecimal characters and `.tar`
- **THEN** Artifactory is not asked about it and it stays checksum-only

#### Scenario: Found only in the cold Artifactory

- **WHEN** the main Artifactory stores no copy of the sha256, and the cold Artifactory stores it at `org/example/processing/processing-client/3.1.0/processing-client-3.1.0.jar`
- **THEN** the package is `pkg:maven/org.example.processing/processing-client@3.1.0`, ours by its internal group

#### Scenario: Cold Artifactory not asked when the main one has a copy

- **WHEN** the main Artifactory stores a copy of the sha256 without a Maven layout
- **THEN** the cold Artifactory is not asked, and no name search runs

#### Scenario: No cold Artifactory

- **WHEN** no cold Artifactory is configured and the main one stores no copy
- **THEN** the name search runs, and nothing else is asked

#### Scenario: Cold Artifactory unreachable

- **WHEN** the cold Artifactory cannot be asked
- **THEN** it is not asked again in the scan, the files only it could have named stay checksum-only, and the inventory has one `COLD_ARTIFACTORY_UNAVAILABLE` finding, whose detail names the cold Artifactory, not the main one

#### Scenario: Name search unreachable

- **WHEN** Artifactory cannot answer the name search for `portal-core-2.4.0.jar`
- **THEN** the scan goes on: the name search is not run again in the scan, the files only it could have proven ours stay checksum-only and not ours, and the inventory has one `NAME_SEARCH_UNAVAILABLE` finding; a file named after a module of an internal group is still ours

#### Scenario: Found nowhere

- **WHEN** no stored copy has a Maven layout or sits in our repository, and the name search finds nothing of ours
- **THEN** the package stays checksum-only with its licenses
