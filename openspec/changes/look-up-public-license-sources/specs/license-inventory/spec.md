## Purpose

How the scan completes the licenses and names that Xray and Artifactory leave missing. Applies to third-party packages and checksum-only files once every released file is read; ownership is governed by `recognise-own-packages` and `recognise-own-files`, unchanged here.

## MODIFIED Requirements

### Requirement: Packages without a license are asked by coordinates

The service SHALL ask Xray for the licenses of every Maven and npm package that has none, at most 100 per call. A call that fails SHALL leave its packages without a license and SHALL NOT fail the inventory.

When public sources are enabled, the service SHALL then ask, for each package that still has no license and is not ours:

- a `golang` module: deps.dev at its version, prefixed with `v` when it lacks one; when deps.dev does not know that version, or the version is `(devel)` or a build hash, and the module path starts with `github.com/`, GitHub's license of the repository named by the path's next two elements;
- a `pub` package: pub.dev's license tags, without `fsf-libre` and `osi-approved`;
- a `cocoapods` package: the license of the root pod's podspec at that version, ignoring the purl's subpath;
- a `swift` package on `github.com`: GitHub's license of its repository.

Licenses found this way SHALL be recorded under the source `PUBLIC_REGISTRY` when the registry answered for the package's version (deps.dev, CocoaPods trunk), and under `PUBLIC_REGISTRY_LATEST` when it answered for the latest version or the repository's default branch (pub.dev, GitHub). A package of any other type SHALL NOT be asked. No package that is ours SHALL be asked.

#### Scenario: Build-info library

- **WHEN** `jackson-databind` has no license and Xray knows it as `Apache-2.0`
- **THEN** its licenses are `Apache-2.0`

#### Scenario: 250 packages

- **WHEN** 250 packages have no license
- **THEN** three calls are made to Xray, of 100, 100 and 50

#### Scenario: Other types

- **WHEN** a `pypi` package has no license
- **THEN** no public source is asked and it keeps no license

#### Scenario: Go module at a published version

- **WHEN** `pkg:golang/github.com/blevesearch/segment@0.9.1` has no license and deps.dev names `Apache-2.0` for `v0.9.1`
- **THEN** its licenses are `Apache-2.0` from `PUBLIC_REGISTRY`, and GitHub is not asked

#### Scenario: Go module built from a source tree

- **WHEN** `pkg:golang/github.com/grafana/grafana/apps/dashboard@(devel)` has no license and GitHub names `AGPL-3.0` for `grafana/grafana`
- **THEN** its licenses are `AGPL-3.0` from `PUBLIC_REGISTRY_LATEST`, and deps.dev is not asked

#### Scenario: One repository, many modules

- **WHEN** two modules under `github.com/grafana/grafana/` both fall back to GitHub in one scan
- **THEN** GitHub is asked once

#### Scenario: Dart package

- **WHEN** `pkg:pub/http@0.13.6` has no license and pub.dev tags the package `license:bsd-3-clause` and `license:osi-approved`
- **THEN** its licenses are `BSD-3-Clause` from `PUBLIC_REGISTRY_LATEST`

#### Scenario: CocoaPods subspec

- **WHEN** `pkg:cocoapods/GoogleUtilities@7.13.3#Logger` has no license
- **THEN** the podspec of `GoogleUtilities` at `7.13.3` is asked, and its license is recorded for the subspec from `PUBLIC_REGISTRY`

#### Scenario: Swift package

- **WHEN** `pkg:swift/github.com/SwiftyBeaver/SwiftyBeaver@1.9.3` has no license and GitHub names `MIT` for `SwiftyBeaver/SwiftyBeaver`
- **THEN** its licenses are `MIT` from `PUBLIC_REGISTRY_LATEST`

#### Scenario: Our package is never sent out

- **WHEN** `pub` internal names list `sample_sdk`, and `pkg:pub/sample_sdk@0.0.1` has no license
- **THEN** pub.dev is not asked and it keeps no license

#### Scenario: Unknown to the source

- **WHEN** pub.dev answers 404 for a package
- **THEN** it keeps no license and no finding is recorded

#### Scenario: Public sources disabled

- **WHEN** public sources are not enabled
- **THEN** no public source is asked, as before this change

### Requirement: Checksum-only files are named by a Maven copy

After reading every file, the service SHALL look up each package Xray knows only by checksum. The first match wins:

1. a file name of 64 lowercase hexadecimal characters followed by `.tar`, or `layer.tar`, is not looked up;
2. a file name starting with an internal group followed by `.`, or named after a module of an internal group in a build read, is ours and not looked up;
3. every stored file with its sha256 in the main Artifactory, in the order it answers; when there is none and a cold Artifactory is configured, every stored file with its sha256 there;
4. when still unnamed and not ours, one search for stored files named after it, kept only in our repositories under an internal group;
5. when still unnamed and not ours, and public sources are enabled, deps.dev's index of package files by its sha256, keeping only Maven answers.

A copy in a repository matching one of our repository patterns SHALL make it ours, unrenamed.

When a copy's path ends in `{artifact}/{version}` and its name starts with `{artifact}-{version}`, or deps.dev answers a Maven package for the sha256, the package SHALL become `pkg:maven/{group}/{artifact}@{version}`. The evidence `CHECKSUM_MATCH` SHALL be added, the licenses found for the unnamed file SHALL NOT be carried over, and the package SHALL be merged with a package of that id if one exists. Among several Maven answers from deps.dev, the one whose artifact name and the file name without its extension contain one another SHALL be taken, else the first by name and version.

#### Scenario: Renamed copy of a Maven Central jar

- **WHEN** Xray reports `generic://sha256:ab12…/io.netty.netty-common-4.1.107.Final.jar` and that sha256 is stored at `io/netty/netty-common/4.1.107.Final/netty-common-4.1.107.Final.jar`
- **THEN** the package is `pkg:maven/io.netty/netty-common@4.1.107.Final` with evidence `BINARY_SCAN` and `CHECKSUM_MATCH`

#### Scenario: Image layer

- **WHEN** the unnamed file is `3f1a…e9b0.tar`, 64 hexadecimal characters and `.tar`
- **THEN** neither Artifactory nor deps.dev is asked about it and it stays checksum-only

#### Scenario: Found only in the cold Artifactory

- **WHEN** the main Artifactory stores no copy of the sha256, and the cold Artifactory stores it at `org/example/processing/processing-client/3.1.0/processing-client-3.1.0.jar`
- **THEN** the package is `pkg:maven/org.example.processing/processing-client@3.1.0`, ours by its internal group

#### Scenario: Cold Artifactory not asked when the main one has a copy

- **WHEN** the main Artifactory stores a copy of the sha256 without a Maven layout
- **THEN** the cold Artifactory is not asked, and the name search runs

#### Scenario: No cold Artifactory

- **WHEN** no cold Artifactory is configured, the main one stores no copy, and public sources are not enabled
- **THEN** the name search runs, and nothing else is asked

#### Scenario: Cold Artifactory unreachable

- **WHEN** the cold Artifactory cannot be asked
- **THEN** it is not asked again in the scan, the files only it could have named stay checksum-only, and the inventory has one `COLD_ARTIFACTORY_UNAVAILABLE` finding

#### Scenario: Copy of a public jar in no cache

- **WHEN** Xray reports `generic://sha256:…/catalina-ha.jar`, no Artifactory stores the sha256, the name search finds nothing of ours, and deps.dev answers `MAVEN org.apache.tomcat:tomcat-catalina-ha 11.0.29`
- **THEN** the package is `pkg:maven/org.apache.tomcat/tomcat-catalina-ha@11.0.29` with evidence `CHECKSUM_MATCH`, merged with Xray's entry of that id

#### Scenario: Ours by the name search

- **WHEN** the name search proves a checksum-only file ours
- **THEN** deps.dev is not asked about it

#### Scenario: Not a Maven answer

- **WHEN** deps.dev answers only an npm package for the sha256
- **THEN** the package stays checksum-only

#### Scenario: Found nowhere

- **WHEN** no stored copy has a Maven layout or sits in our repository, the name search finds nothing of ours, and deps.dev knows no Maven package for the sha256
- **THEN** the package stays checksum-only with its licenses

## ADDED Requirements

### Requirement: A public source that fails never fails the inventory

When a public source cannot answer (a network error, a timeout, HTTP 429 or 5xx), the service SHALL leave the package as it was, SHALL NOT ask that source again in the same scan, and SHALL record one note-level finding `PUBLIC_SOURCE_UNAVAILABLE` per source per scan, naming the source and the number of lookups it left unanswered. A failure SHALL NOT be remembered beyond the scan.

#### Scenario: pub.dev down

- **WHEN** pub.dev times out for the first of 40 Dart packages without a license
- **THEN** the other 39 are not asked of pub.dev, all 40 keep no license, the inventory completes, and it holds one `PUBLIC_SOURCE_UNAVAILABLE` finding for pub.dev with `40 lookups left unanswered`

#### Scenario: deps.dev down for a Go module

- **WHEN** deps.dev fails for `pkg:golang/github.com/a/b@1.0.0`
- **THEN** GitHub is not asked in its place and the module keeps no license

#### Scenario: GitHub rate limit

- **WHEN** GitHub answers 403 or 429 with its rate limit exhausted
- **THEN** it is treated as unavailable, as above

#### Scenario: Next scan

- **WHEN** a source failed in one scan and answers in the next
- **THEN** the next scan asks it again

### Requirement: Public answers are reused

The service SHALL ask each public source at most once per id within a scan. Across scans, it SHALL reuse an answer, including an answer that the source does not know the id, until the configured cache time has passed since it was received.

#### Scenario: Two reports of one component

- **WHEN** two reports in the same hour ask pub.dev about the same 120 packages, with the cache time at `PT24H`
- **THEN** pub.dev is asked about each package once in all
