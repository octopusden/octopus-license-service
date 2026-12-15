## Purpose

What the license runner writes for a release and how it is published to DMS. Governs the runner's output directory and the DMS coordinates it hands the build; it does not govern whether a build fails on a violation.

## ADDED Requirements

### Requirement: The license zip holds one zip per released file

For a DONE FULL report, `<component>-<version>-licenses.zip` SHALL hold `license-report.html`, the service's `NOT-CHECKED.txt` when there is one, and one zip per folder of the service's zip, holding that folder's files at its root. The zip of a declared Maven file or image SHALL be named `<artifactId>-<version>-<classifier>.zip` from its DMS name; any other zip SHALL be `other/<folder>.zip`, so it cannot share a name with a DMS file name.

#### Scenario: Two read files

- **WHEN** the service's zip has folders for `com.example.acme:acme-server:zip` and `com.example.acme:acme-tools:jar`, version 2.4.0
- **THEN** the license zip holds `acme-server-2.4.0-licenses-zip.zip` and, since `acme-tools` is not declared, `other/acme-tools-2.4.0.jar.zip`, each with `THIRD-PARTY.txt` at its root

#### Scenario: A file share entry

- **WHEN** the service's zip has a folder `Builder-1.12.61.exe` for a `FILE_SHARE` entry
- **THEN** the license zip holds `other/Builder-1.12.61.exe.zip`

#### Scenario: No file was read

- **WHEN** the service's zip has only `NOT-CHECKED.txt`
- **THEN** the license zip holds `license-report.html` and `NOT-CHECKED.txt`, and no inner zip

### Requirement: Inner zips are reproducible

The runner SHALL write the same bytes for an inner zip whenever the folder's files are the same.

#### Scenario: Two runs, same content

- **WHEN** two runs get the same folder content
- **THEN** both inner zips have the same sha256

### Requirement: Declared Maven files and images get a DMS license zip

The runner SHALL write `dms/` with one license zip per released file that the registry declares, that has a folder, and whose kind is `MAVEN` or `DOCKER`, and SHALL set the TeamCity parameter `DMS_LICENSES_ARTIFACTS_COORDINATES` to their `file:` coordinates with `artifactId` and `classifier`, comma separated.

#### Scenario: A file found through a pattern

- **WHEN** `com.example.acme:acme-tools:jar` has a folder but is not declared
- **THEN** `dms/` has no license zip for it and the coordinates leave it out

#### Scenario: A declared file that was not read

- **WHEN** a declared file has no folder
- **THEN** the coordinates leave it out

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
- **THEN** their license zips are artifactId `app` with classifiers `licenses-docker-team-a` and `licenses-docker-team-b`

#### Scenario: Names that still clash with the group added

- **WHEN** two files' names are still equal after the group is added, as for `com.a:app:zip` and `com_a:app:zip`
- **THEN** neither gets a DMS name, neither is in the coordinates, the build log warns and names both entries, and every other file is still published

#### Scenario: Two names that give the same DMS file name

- **WHEN** two different names give the same file name at the version, as `g:app:zip:1-licenses-zip` and `g:app-1-licenses-zip:zip` both give `app-1-licenses-zip-1-licenses-zip.zip` at version `1`
- **THEN** neither gets a DMS name, each is `other/<folder>.zip` in the outer zip, and every other file is still published

#### Scenario: Another tag of a declared image is read too

- **WHEN** the registry declares `team/app:1` and the build also has `team/app:2`, and both are read
- **THEN** only `team/app:1` is named, `app : licenses-docker`, and is published; `team/app:2` is `other/<folder>.zip` and is not in the coordinates

#### Scenario: A folder name that equals a DMS file name

- **WHEN** declared `g:app:zip:linux_1` gets `app-1-licenses-zip-linux_1.zip` at version `1`, and an undeclared image has the folder `app-1-licenses-zip-linux_1`
- **THEN** the license zip holds both, the image as `other/app-1-licenses-zip-linux_1.zip`, and every declared file is still published

#### Scenario: A name that is another file's plain name

- **WHEN** `com.a:app:zip` and `com.b:app:zip` get their groups added, and `x:app:zip:com_a` has the plain name `app : licenses-zip-com_a`
- **THEN** `com.a:app:zip` gets no DMS name, so the portal's plain-first lookup for `x:app:zip:com_a` cannot find its zip

### Requirement: Nothing to publish sets no coordinates

The runner SHALL NOT set `DMS_LICENSES_ARTIFACTS_COORDINATES` when no declared file has a license zip, so the upload step finds no coordinates and does nothing. The HTML report SHALL NOT be among the coordinates.

#### Scenario: No declared file was read

- **WHEN** a DONE FULL report has no declared file with a folder
- **THEN** the runner prints no `setParameter` message and writes no `dms/`

### Requirement: No DMS output without a full report

The runner SHALL NOT write `dms/` unless the report is DONE in FULL mode, and SHALL remove an earlier run's `dms/` and `license-report.html` before it starts.

#### Scenario: Excluded component

- **WHEN** the report is EXCLUDED
- **THEN** there is no `dms/` directory, no coordinates are set, and `license-report.html` gives the exclusion reason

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

### Requirement: The coordinates are a valid TeamCity service message

The runner SHALL print the parameter as `##teamcity[setParameter name='DMS_LICENSES_ARTIFACTS_COORDINATES' value='…']`, with `|`, `'`, `[`, `]` and line breaks escaped as TeamCity requires.

#### Scenario: A value with reserved characters

- **WHEN** the value holds `|`, `'`, `[`, `]` or a line break
- **THEN** each is written as `||`, `|'`, `|[`, `|]`, `|n` or `|r`

#### Scenario: A comma in the agent path

- **WHEN** the output folder's path holds a comma
- **THEN** the comma is written as `%2C` in the file URI, so DMS reads one coordinate per file
