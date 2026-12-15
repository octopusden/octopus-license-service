## Purpose

What the license runner writes for a release and how it is published to DMS. Governs the runner's output directory and the `Publish License Files to DMS` metarunner; it does not govern whether a build fails on a violation.

## ADDED Requirements

### Requirement: The license zip holds one zip per released file

For a DONE FULL report, `<component>-<version>-licenses.zip` SHALL hold `license-report.html`, the service's `NOT-CHECKED.txt` when there is one, and one zip per folder of the service's zip, holding that folder's files at its root. The zip of a Maven file or image SHALL be named `<artifactId>-<version>-<classifier>.zip` from its DMS name; any other zip SHALL be `<folder>.zip`.

#### Scenario: Two read files

- **WHEN** the service's zip has folders for `com.example.acme:acme-server:zip` and `com.example.acme:acme-tools:jar`, version 2.4.0
- **THEN** the license zip holds `acme-server-2.4.0-licenses-zip.zip` and `acme-tools-2.4.0-licenses-jar.zip`, each with `THIRD-PARTY.txt` at its root

#### Scenario: A file share entry

- **WHEN** the service's zip has a folder `Builder-1.12.61.exe` for a `FILE_SHARE` entry
- **THEN** the license zip holds `Builder-1.12.61.exe.zip`

#### Scenario: No file was read

- **WHEN** the service's zip has only `NOT-CHECKED.txt`
- **THEN** the license zip holds `license-report.html` and `NOT-CHECKED.txt`, and no inner zip

### Requirement: Inner zips are reproducible

The runner SHALL write the same bytes for an inner zip whenever the folder's files are the same.

#### Scenario: Two runs, same content

- **WHEN** two runs get the same folder content
- **THEN** both inner zips have the same sha256

### Requirement: Declared Maven files and images get a DMS license zip

The runner SHALL write `dms/` with one license zip per released file that the registry declares, that has a folder, and whose kind is `MAVEN` or `DOCKER`, and a line for it in `dms/dms-artifacts.txt` of type `compliance-artifacts`.

#### Scenario: A file found through a pattern

- **WHEN** `com.example.acme:acme-tools:jar` has a folder but is not declared
- **THEN** `dms/` has no license zip for it and the manifest has no line for it

#### Scenario: A declared file that was not read

- **WHEN** a declared file has no folder
- **THEN** the manifest has no line for it

### Requirement: The DMS name follows the distribution artifact

A Maven file `g:a:ext[:c]` SHALL get artifactId `a` and classifier `licenses-<ext>`, followed by `-<c>` when it has a classifier. An image `path/name[:tag]` SHALL get artifactId `name`, its last path segment, and classifier `licenses-docker`. When two Maven or image files of one report get the same artifactId and classifier, each SHALL get `-<group>` added to its classifier: the groupId for Maven, the image path before the name for an image. Every character outside `[A-Za-z0-9_-]` SHALL become `_`.

#### Scenario: A zip

- **WHEN** the entry is `com.example.x:app:zip`
- **THEN** the license zip is artifactId `app`, classifier `licenses-zip`

#### Scenario: A tar.gz with a classifier

- **WHEN** the entry is `com.example.x:app:tar.gz:linux`
- **THEN** the license zip is artifactId `app`, classifier `licenses-tar_gz-linux`

#### Scenario: An image

- **WHEN** the entry is `octopusden/app-server:1.2`
- **THEN** the license zip is artifactId `app-server`, classifier `licenses-docker`

#### Scenario: An image with a longer path

- **WHEN** the entry is `octopusden/app/app-server:1.2`
- **THEN** the license zip is artifactId `app-server`, classifier `licenses-docker`

#### Scenario: Same artifact name, different group

- **WHEN** `com.a:app:zip` and `com.b:app:zip` are both declared and read
- **THEN** their license zips are artifactId `app` with classifiers `licenses-zip-com_a` and `licenses-zip-com_b`

#### Scenario: Same image name, different path

- **WHEN** `team-a/app:1.2` and `team-b/app:1.2` are both declared and read
- **THEN** their license zips are artifactId `app` with classifiers `licenses-docker-team_a` and `licenses-docker-team_b`

### Requirement: The HTML report goes to DMS as a report

When `dms/` is written, it SHALL hold `license-report.html` and a manifest line of type `report`, artifactId `license-report`, no classifier.

#### Scenario: No declared file was read

- **WHEN** a DONE FULL report has no declared file with a folder
- **THEN** the manifest holds the `report` line only

### Requirement: No DMS output without a full report

The runner SHALL NOT write `dms/` unless the report is DONE in FULL mode, and SHALL remove an earlier run's `dms/` and `license-report.html` before it starts.

#### Scenario: Excluded component

- **WHEN** the report is EXCLUDED
- **THEN** there is no `dms/` directory, and `license-report.html` gives the exclusion reason

#### Scenario: Reused output directory

- **WHEN** an earlier run left `dms/` and this run's service is unavailable
- **THEN** no `dms/` directory is left

### Requirement: The readable report

`license-report.html` SHALL be one page with no script and no external file, every value escaped. For a DONE report it SHALL show the status, trust level and reasons, the counts per verdict, the violations, disagreements, exceptions and missing license texts, and, for a FULL report, each released file's libraries and licenses from its `licenses.xml`.

#### Scenario: A library name with markup

- **WHEN** a license name is `<script>`
- **THEN** the page shows the text `<script>` and holds no script element

#### Scenario: A CHECK report

- **WHEN** a CHECK report is DONE
- **THEN** the page shows the summary sections and no per-file library tables

### Requirement: A published version keeps its first license files

Before uploading, the `Publish License Files to DMS` step SHALL ask DMS whether the component version is published. When it is, the step SHALL upload nothing, neither the license zips nor the report, and SHALL pass with a warning. When DMS can't answer, the step SHALL warn and upload as for an unpublished version.

#### Scenario: Rerun of a published release

- **WHEN** the step runs for a version DMS lists as published
- **THEN** it warns that the version is already published, uploads nothing, and passes

#### Scenario: Another version is published

- **WHEN** DMS lists a different version of the component as published, and this one as not published
- **THEN** the step uploads every manifest line

#### Scenario: DMS can't say

- **WHEN** the versions request fails
- **THEN** the step warns and uploads every manifest line

### Requirement: Publishing fails only on a failed upload

The `Publish License Files to DMS` step SHALL pass with a warning when there is nothing to publish: no `dms/` directory or an empty manifest. It SHALL upload each manifest line on its own, and when any upload fails it SHALL try the remaining lines, then fail naming every file that failed.

#### Scenario: No DMS directory

- **WHEN** the step runs and `dms/` does not exist
- **THEN** it warns that there is nothing to publish and passes

#### Scenario: One upload fails

- **WHEN** the second of three uploads fails
- **THEN** the step uploads the third, reports a build problem naming the second, and fails
