## Purpose

Which libraries of a license inventory are ours. Applies to the `ours` fact each library carries; judging licenses stays outside this spec.

## MODIFIED Requirements

### Requirement: Each library records whether it is ours

The service SHALL mark a library as ours when any of these holds, and SHALL NOT mark any other library as ours:

- its id is a Maven id whose group starts with an internal group;
- its id is a checksum-only id whose file name starts with an internal group followed by `.`, or with a copy of its sha256 stored in a repository whose name starts with one of our repository prefixes and ends with `local`;
- its package type has internal names configured and its name starts with one of them, followed by the end of the name, `.`, `:` or `/`;
- it is a Go module whose path starts with `./` or `../`, or whose first path element contains no `.`, unless it is `std` or `stdlib`;
- it is a Maven id whose group contains no `.` and equals the group or the artifact of a module of a build read for the same component version.

A checksum-only file renamed to Maven coordinates SHALL be marked by its new id.

#### Scenario: Maven library of an internal group

- **WHEN** the internal groups are `org.example` and a library is `pkg:maven/org.example.portal/portal-plugins@2.4.0-118`
- **THEN** it is ours

#### Scenario: Third-party Maven library

- **WHEN** a library is `pkg:maven/org.springframework/spring-core@6.1.4`
- **THEN** it is not ours

#### Scenario: Checksum-only file named after an internal group

- **WHEN** a checksum-only file is named `org.example.portal.portal-core-2.4.0.jar`
- **THEN** it is ours, and Artifactory is not asked about its checksum

#### Scenario: Checksum-only file stored in our repository

- **WHEN** a checksum-only file `vendor-blob.so` has a copy in `rnd-releases-local`, and `rnd-` is one of our repository prefixes
- **THEN** it is ours and it is not renamed

#### Scenario: Checksum-only file stored only in a remote cache

- **WHEN** a checksum-only file's only copy is in `maven-central-cache` under `io/netty/netty-common/4.1.107.Final/`
- **THEN** it is renamed to `pkg:maven/io.netty/netty-common@4.1.107.Final` and is not ours

#### Scenario: Go module under an internal name

- **WHEN** the internal names of `golang` are `git.example.com` and a library is `pkg:golang/git.example.com/system/config-service/core@v1.4.0`
- **THEN** it is ours

#### Scenario: Internal name matched only up to a boundary

- **WHEN** the internal names of `golang` are `git.example.com` and a library is `pkg:golang/git.example.community/tools@v1.0.0`
- **THEN** it is not ours

#### Scenario: Exact module path as an internal name

- **WHEN** the internal names of `golang` are `github.com/ex/logview` and the libraries are `pkg:golang/github.com/ex/logview/pkg@v0.3.0` and `pkg:golang/github.com/ex/other@v1.0.0`
- **THEN** the first is ours and the second is not

#### Scenario: Internal name of an id that is not a purl

- **WHEN** the internal names of `helm` are `observability-suite` and a library is `helm://observability-suite:1.0.280`
- **THEN** it is ours

#### Scenario: Pod under an internal name

- **WHEN** the internal names of `cocoapods` are `AuthenticationSdk` and a library is `pkg:cocoapods/AuthenticationSdk@2.3.0`
- **THEN** it is ours

#### Scenario: Purl without a version

- **WHEN** the internal names of `cocoapods` are `AuthenticationSdk` and a library is `pkg:cocoapods/AuthenticationSdk`
- **THEN** it is ours

#### Scenario: Go module replaced by a sibling folder

- **WHEN** a library is `pkg:golang/../shared-lib@v0.0.0`
- **THEN** it is ours

#### Scenario: Go module without a host

- **WHEN** the libraries are `pkg:golang/shared-lib@v1.0.0` and `pkg:golang/command-line-arguments@(devel)`
- **THEN** both are ours

#### Scenario: Third-party Go module

- **WHEN** a library is `pkg:golang/github.com/prometheus/client_golang@v1.19.0`
- **THEN** it is not ours

#### Scenario: Go standard library

- **WHEN** a library is `pkg:golang/stdlib@1.22.1`
- **THEN** it is not ours

#### Scenario: Sibling subproject under the build's group

- **WHEN** a build read for the component version has the module `nfc_card:sdk:4.13.3` and a library is `pkg:maven/nfc_card/hexec@4.13.3`
- **THEN** it is ours

#### Scenario: Sibling subproject under the root project's name

- **WHEN** a build read for the component version has the module `org.example.tf:simicx-tests:1.0.158` and a library is `pkg:maven/simicx-tests/message-defs@1.0.158`
- **THEN** it is ours

#### Scenario: Dotless third-party group with no matching module

- **WHEN** no build read for the component version has a module with group or artifact `xerces`, and a library is `pkg:maven/xerces/xmlParserAPIs@2.6.2`
- **THEN** it is not ours

#### Scenario: Dotless group of a module at another version

- **WHEN** a build read for the component version has the module `org.example:log4j:2.4.0` and a library is `pkg:maven/log4j/log4j@1.2.17`
- **THEN** it is not ours: subprojects of one build share its version, a third-party library under the same name does not

#### Scenario: Dotted group equal to a module's group

- **WHEN** a build read for the component version has the module `org.acme:app:1.0` and a library is `pkg:maven/org.acme/acme-client@3.0`
- **THEN** it is not ours by this rule: only a group without `.` is Gradle's default group

#### Scenario: Other package types

- **WHEN** no internal names are configured for `npm` and a library is `pkg:npm/left-pad@1.3.0`
- **THEN** it is not ours
