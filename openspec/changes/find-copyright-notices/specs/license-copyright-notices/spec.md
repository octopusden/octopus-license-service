## Purpose

Which libraries of a `FULL` report get a copyright notice looked up, where the notice is found, and what a library gets when none is. It governs the notice of a library version; writing it into the zip is `license-files`, and which licenses require one is `license-policy`.

## ADDED Requirements

### Requirement: Only allowed third-party libraries whose license requires holders or a NOTICE file are looked up

The service SHALL look up the copyright notice of a library only when its verdict is `ALLOWED`, it has a package URL, and at least one of its licenses, after any override, requires its holders or its NOTICE file. A `CHECK` report SHALL look up nothing.

#### Scenario: An allowed MIT library

- **WHEN** `pkg:npm/left-pad@1.3.0` is `ALLOWED` with `MIT`, and `MIT` requires its holders
- **THEN** its notice is looked up

#### Scenario: Dual-licensed

- **WHEN** a library is `ALLOWED` with `Apache-2.0` and `GPL-2.0`, and only `Apache-2.0` requires its NOTICE file
- **THEN** its notice is looked up

#### Scenario: Our own library

- **WHEN** a library's verdict is `INTERNAL`
- **THEN** its notice is not looked up

#### Scenario: A violation

- **WHEN** a library's verdict is `NOT_ALLOWED` or `UNKNOWN`
- **THEN** its notice is not looked up

#### Scenario: A quick check

- **WHEN** a `CHECK` report runs
- **THEN** no package is read for a notice

### Requirement: The license files are the first source of holders

The service SHALL read the library's own license files (`LICENSE`, `LICENCE`, `COPYING`, `COPYRIGHT`, `NOTICE`, with any suffix, any case) from its package in Artifactory, take as its own those at most one folder deeper than the shallowest, and take their copyright lines as the holders. The outcome SHALL be `LICENSE_FILES` when any holder is found.

#### Scenario: A NOTICE file names the holder

- **WHEN** the jar's `META-INF/NOTICE.txt` holds `Copyright (c) 2002-2024 Pivotal, Inc.`
- **THEN** the outcome is `LICENSE_FILES` and the holders include that line

#### Scenario: A copied library's license

- **WHEN** a jar holds `META-INF/LICENSE` and `META-INF/maven/x/third_party/y/LICENSE`
- **THEN** only `META-INF/LICENSE` is read for holders

#### Scenario: A license template

- **WHEN** the only copyright line is `Copyright [yyyy] [name of copyright owner]`
- **THEN** it names no holder

#### Scenario: The GPL's own copyright

- **WHEN** a `COPYING` file holds the GNU Lesser General Public License text with `Copyright (C) 1991, 1999 Free Software Foundation, Inc.`
- **THEN** that line is not a holder

### Requirement: Source headers add a holder the license files miss

When the license files name a holder, the service SHALL add a holder selected from the source headers whom no license-file holder covers, if the statements it covers head at least one in five of the library's code files.

#### Scenario: The original authors

- **WHEN** the license files name `Pivotal`, and `Copyright 2002-2024 the original author or authors.` heads 1,002 of 1,013 code files
- **THEN** that statement is added to the holders

#### Scenario: A few copied files

- **WHEN** the license files name `FasterXML`, and `Copyright 2008 Google Inc.` heads 12 of 420 code files
- **THEN** no holder is added

#### Scenario: Already covered

- **WHEN** the license files name `Copyright (c) 2020 Acme Corp` and the headers name `Copyright 2021 Acme Corporation`
- **THEN** no holder is added

### Requirement: Source headers are the second source of holders

When the license files name no holder, the service SHALL read the copyright lines in the first 40 lines of each of the library's own code files, and keep each holder that heads at least one in five of the files that have such a line, at most five, or the most common one when none does. The outcome SHALL be `SOURCE_HEADERS` when any holder is kept. A Maven library's code SHALL be read from its `-sources.jar`; any other library's from its package.

#### Scenario: One holder in the headers

- **WHEN** a Go module has no license file holder, and `Copyright 2019 The Foo Authors` heads 80 of its 95 code files
- **THEN** the outcome is `SOURCE_HEADERS` with that holder

#### Scenario: Test and vendored code

- **WHEN** a holder heads only files under `vendor/` or `test/`
- **THEN** it is not counted

### Requirement: A library with no holder gets a label

When neither source names a holder, the service SHALL label the library:

- `NONE_IN_SOURCES` when its code was read and has at least one code file;
- `NO_SOURCES` when its package was read, no read failed, and no code file was read;
- `UNKNOWN` when its package could not be found, or a read failed.

A label SHALL NOT trigger any further lookup.

#### Scenario: Sources without a copyright line

- **WHEN** a library's 40 code files have no copyright line and its license files none either
- **THEN** it is labelled `NONE_IN_SOURCES`

#### Scenario: No sources jar

- **WHEN** a Maven library's jar was read, it has no `-sources.jar`, and the jar's license files name no holder
- **THEN** it is labelled `NO_SOURCES`

#### Scenario: Not in Artifactory

- **WHEN** neither the jar nor the aar of a Maven library exists
- **THEN** it is labelled `UNKNOWN`

#### Scenario: The sources jar could not be read

- **WHEN** a Maven library's jar was read and names no holder, and reading its `-sources.jar` failed
- **THEN** it is labelled `UNKNOWN`, not `NO_SOURCES`

### Requirement: A library's NOTICE file is kept

The service SHALL keep the text of each of the library's own `NOTICE` files, whatever the outcome; whether it ships depends on the library's licenses (`license-files`).

#### Scenario: Apache library with a NOTICE

- **WHEN** an Apache-2.0 jar holds `META-INF/NOTICE`
- **THEN** its text is kept with the notice

### Requirement: An Artifactory failure never fails the report

When Artifactory cannot answer a read after its retries, the service SHALL decide the library from what it did read, label it `UNKNOWN` if that names no holder, finish the report, and look the library up again in a later report.

#### Scenario: Artifactory times out

- **WHEN** every read of a library's package times out
- **THEN** it is labelled `UNKNOWN` and the report ends `DONE`

#### Scenario: Holders already read

- **WHEN** a Maven library's jar names a holder and reading its `-sources.jar` fails
- **THEN** its outcome is `LICENSE_FILES` with those holders, without the cross-check

#### Scenario: The next report

- **WHEN** a later report needs the same library and Artifactory answers
- **THEN** its package is read again

#### Scenario: A body cut mid-stream

- **WHEN** the connection breaks while a package is streaming
- **THEN** that read failed, and the next report reads the package again

#### Scenario: A zip cut between two entries

- **WHEN** a zip body ends where its next entry would start, without its central directory
- **THEN** that read failed, as if cut mid-entry, and nothing it found is kept

#### Scenario: Artifactory answers too slowly for the report

- **WHEN** a report's lookups are not all settled within `license-service.notices.report-budget`
- **THEN** each library still being read is `UNKNOWN` for that report, the report ends `DONE`, and the read goes on for later reports

#### Scenario: The service stops

- **WHEN** the service stops while reports wait for reads
- **THEN** each of those libraries is `UNKNOWN`, and no report waits for a read that will never run

### Requirement: A library version is read once per process

The service SHALL keep the notice of a library version it has read and reuse it for later reports, and SHALL make reports that need the same version at the same time wait for one read.

#### Scenario: Two components with the same library

- **WHEN** two reports one after the other both need `pkg:maven/org.slf4j/slf4j-api@2.0.9`
- **THEN** its package is read once

### Requirement: Each package type is read from its configured repository

The service SHALL read each package type's archives from the Artifactory repository set for it in `license-service.notices.repositories` (`maven`, `npm`, `golang`, `pypi`, `pub`), and SHALL NOT start without any of the five; the startup error SHALL name the missing setting.

#### Scenario: A Maven library

- **WHEN** `license-service.notices.repositories.maven` is `maven-virtual` and `pkg:maven/junit/junit@4.13` is looked up
- **THEN** its jar is read from `maven-virtual/junit/junit/4.13/junit-4.13.jar`

#### Scenario: A repository not set

- **WHEN** `license-service.notices.repositories.pub` is empty
- **THEN** the service does not start, and its error names `license-service.notices.repositories.pub`
