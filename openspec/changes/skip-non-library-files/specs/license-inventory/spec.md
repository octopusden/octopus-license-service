## Purpose

Which checksum-only files the scan looks up. Applies to naming files Xray knew only by checksum; reading files and ownership are unchanged.

## MODIFIED Requirements

### Requirement: Checksum-only files are named by a Maven copy

After reading every file, the service SHALL look up each package Xray knows only by checksum, unless its file name is 64 lowercase hexadecimal characters followed by `.tar` or is `layer.tar`, its file name starts with an internal group followed by `.`, or a copy with its sha256 is stored in a repository whose name starts with an own-repository prefix and ends with `local`, among every stored file with that sha256, in the order Artifactory answers. When a copy's path ends in `{artifact}/{version}` and its name starts with `{artifact}-{version}`, the package SHALL become `pkg:maven/{group}/{artifact}@{version}`, with evidence `CHECKSUM_MATCH` added, without the licenses found for the unnamed file, merged with a package of that id if one exists.

#### Scenario: Renamed copy of a Maven Central jar

- **WHEN** Xray reports `generic://sha256:ab12…/io.netty.netty-common-4.1.107.Final.jar` and that sha256 is stored at `io/netty/netty-common/4.1.107.Final/netty-common-4.1.107.Final.jar`
- **THEN** the package is `pkg:maven/io.netty/netty-common@4.1.107.Final` with evidence `BINARY_SCAN` and `CHECKSUM_MATCH`

#### Scenario: Ours by file name

- **WHEN** the unnamed file is `com.example.internal.parser-1.2.jar` and `com.example.internal` is an internal group
- **THEN** it is not looked up and stays checksum-only

#### Scenario: Image layer

- **WHEN** the unnamed file is `3f1a…e9b0.tar`, 64 hexadecimal characters and `.tar`
- **THEN** Artifactory is not asked about it and it stays checksum-only

#### Scenario: Found nowhere

- **WHEN** no stored copy has a Maven layout
- **THEN** the package stays checksum-only with its licenses
