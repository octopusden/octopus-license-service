## Purpose

What a finished report's download says about each library's copyright: the holders in the license texts, the `NOTICE` files in `THIRD-PARTY-NOTICES.txt`, the copyright placeholder, and where `licenses.xml` points for a text. The folders, `THIRD-PARTY.txt` and which texts a folder holds are governed by the license files change and do not change here.

## ADDED Requirements

### Requirement: A license text carries the holders of its libraries

For each license text a folder holds whose license requires its holders, the service SHALL write, once, a block naming each library of that folder with that license whose notice was looked up, in the folder's library order. Each library is followed by its copyright lines, or by its label in words when it has none. In a plain registry text, the block SHALL replace the text's `${COPYRIGHT}` line, or come before the text when it has none. In an HTML registry text, it SHALL be HTML-escaped in a `<pre>` element replacing that line, or come right after the `<body>` opening tag when there is none. When the text was downloaded, is missing, or is HTML without either, the block SHALL be written to its own file, `<license> - copyright.txt`, and no holder SHALL be dropped.

#### Scenario: Two MIT libraries

- **WHEN** a folder holds `is-number` 7.0.0 (holder `Copyright (c) 2014-present, Jon Schlinkert.`) and `kind-of` 6.0.3 (holder `Copyright (c) 2014-2017, Jon Schlinkert.`), both MIT, and the MIT text starts with `${COPYRIGHT}`
- **THEN** `mit - mit.txt` starts with `is-number (pkg:npm/is-number@7.0.0):`, its holder indented, then `kind-of (pkg:npm/kind-of@6.0.3):`, its holder indented, then the MIT text once

#### Scenario: A labelled library

- **WHEN** `left-pad` 1.3.0 (MIT) is labelled `NONE_IN_SOURCES`
- **THEN** `mit - mit.txt` names it with `No copyright notice in its license files or source code.`

#### Scenario: A text without the placeholder

- **WHEN** `logback-core` is EPL-1.0, EPL-1.0 requires its holders, and its text has no `${COPYRIGHT}` line
- **THEN** `epl-1.0 - epl-1.0.txt` starts with the block, a blank line, then the EPL text unchanged

#### Scenario: Dual-licensed

- **WHEN** a library is MIT and EPL-1.0, and both require their holders
- **THEN** it is named in both `mit - mit.txt` and `epl-1.0 - epl-1.0.txt`

#### Scenario: An HTML text with the placeholder

- **WHEN** ICU requires its holders, `licenses/ICU.html` has a `${COPYRIGHT}` line, and `icu4j` 74.2 has the holder `Copyright (c) 2016 and later Unicode, Inc. and others.`
- **THEN** `icu - icu.html` has, in place of that line, a `<pre>` element naming `icu4j` with that holder, HTML-escaped, and is otherwise unchanged

#### Scenario: An HTML text without the placeholder

- **WHEN** an HTML registry text of a listed license has no `${COPYRIGHT}` line
- **THEN** the `<pre>` element comes right after its `<body>` opening tag

#### Scenario: A downloaded text

- **WHEN** `h2` 2.2.224 is H2-1.0, H2-1.0 requires its holders, and its text was downloaded from a URL
- **THEN** the downloaded text is written as it came, and `h2-1.0 - copyright.txt` holds the block naming `h2`

#### Scenario: No text at all

- **WHEN** a listed license has no registry entry, or its download failed
- **THEN** its libraries' block is written to `<license> - copyright.txt`

#### Scenario: A license that requires no holders

- **WHEN** Apache-2.0 is not on `licenses-copyright.txt`
- **THEN** `apache-2.0 - apache-2.0.txt` has no block

### Requirement: No shipped text shows the placeholder

Where no block replaces it, the service SHALL write a license text without its `${COPYRIGHT}` lines and the one blank line right after each. A text with no such line and no block SHALL be written byte for byte as the registry gives it.

#### Scenario: No lists in the registry

- **WHEN** the registry's MIT text is `${COPYRIGHT}`, a blank line, then `Permission is hereby granted…`, and the registry has no `licenses-copyright.txt`
- **THEN** `mit - mit.txt` starts with `Permission is hereby granted…`

#### Scenario: A text without the placeholder

- **WHEN** the Apache-2.0 text holds `Copyright [yyyy] [name of copyright owner]` in its appendix and no `${COPYRIGHT}` line, and Apache-2.0 requires no holders
- **THEN** `apache-2.0 - apache-2.0.txt` is the registry's text unchanged

### Requirement: Each folder holds the NOTICE files of its libraries

When the license registry lists any license on `licenses-notice-file.txt`, the download of a `DONE` `FULL` report SHALL hold `THIRD-PARTY-NOTICES.txt` in every folder. It SHALL have one section per library of that folder that has a license on that list and at least one own `NOTICE` file, in the folder's library order, each holding only that library's `NOTICE` texts. When the list names nothing, no folder SHALL hold the file.

#### Scenario: Two Apache libraries

- **WHEN** `spring-core` 6.1.3 and `commons-io` 2.15.1 are in the folder, both Apache-2.0, each with a `META-INF/NOTICE.txt`
- **THEN** the file has two sections, `spring-core (org.springframework:spring-core:6.1.3)` with its NOTICE under `NOTICE (META-INF/NOTICE.txt):`, and `commons-io (commons-io:commons-io:2.15.1)` with its own

#### Scenario: An Apache library without a NOTICE

- **WHEN** an Apache-2.0 library has no `NOTICE` file
- **THEN** it has no section

#### Scenario: An MIT library with a NOTICE

- **WHEN** an MIT library has a `NOTICE` file and MIT is not on `licenses-notice-file.txt`
- **THEN** it has no section

#### Scenario: None in the folder

- **WHEN** no library of a folder has a NOTICE file to ship
- **THEN** its file says `No third-party dependency of this file has a NOTICE file to ship.`

#### Scenario: An Apache library that could not be read

- **WHEN** an Apache-2.0 library's package could not be read
- **THEN** it is named after the sections under `Not checked for a NOTICE file, the package could not be read:`, and the file does not say that no dependency has a NOTICE file

#### Scenario: A Maven library whose jar failed and whose sources named a holder

- **WHEN** an Apache-2.0 Maven library's jar could not be read, and its `-sources.jar` names a holder
- **THEN** it is named as not checked all the same

#### Scenario: No list

- **WHEN** the license registry has no `licenses-notice-file.txt`
- **THEN** no folder holds `THIRD-PARTY-NOTICES.txt`

### Requirement: THIRD-PARTY.txt does not change

`THIRD-PARTY.txt` SHALL stay byte for byte as it is without notices.

#### Scenario: Notices found

- **WHEN** notices were found for every library of a folder
- **THEN** that folder's `THIRD-PARTY.txt` is the same as when none were

## MODIFIED Requirements

### Requirement: licenses.xml follows the plugin's license summary

Each folder SHALL hold `licenses.xml` with `licenseSummary/dependencies/dependency` per listed library: `groupId`, `artifactId`, `version`, and `licenses/license` with `name` and a `url`. A non-Maven library SHALL use its purl type as `groupId`; a checksum-only file `generic` and no `version`. The `url` SHALL be:

- the name of the license's text file in the same folder, as written there, when the folder holds it;
- the text's URL, when the registry gives it only as a URL and it could not be downloaded;
- absent, when the license has no registry entry.

#### Scenario: A registry text

- **WHEN** a library is `EPL-1.0`, whose registry entry is `licenses/EPL-1.0.txt`
- **THEN** its `url` is `epl-1.0 - epl-1.0.txt`

#### Scenario: Two licenses with one file name

- **WHEN** `Foo/Bar` and `Foo_Bar` have different texts, so the second is written as `foo_bar - x-2.txt`
- **THEN** the `url` of `Foo_Bar` is `foo_bar - x-2.txt`

#### Scenario: A downloaded text

- **WHEN** `oswego-concurrent`'s text was downloaded from a URL ending in `sun-u.c.license.pdf`
- **THEN** its `url` is `oswego-concurrent - sun-u.c.license.pdf`

#### Scenario: A failed download

- **WHEN** `H2-1.0`'s URL text could not be downloaded
- **THEN** its `url` is that URL

#### Scenario: No registry entry

- **WHEN** a library's license has no entry in `licenses.properties`
- **THEN** its `license` element has a `name` and no `url`
