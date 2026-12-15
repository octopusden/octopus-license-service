## Purpose

What the report summary says about the released files. Only `releasedFiles` is governed here; the rest of the summary is unchanged.

## ADDED Requirements

### Requirement: The summary lists every selected released file with its folder

A DONE report's summary SHALL list every released file selected for the scan, in listing order, each with its `entry`, `kind`, whether the components registry declares it, and the name of its folder in the license files zip. `folder` SHALL be null for a file that has no folder, and for every file of a CHECK report.

#### Scenario: A read, declared Maven file

- **WHEN** the registry declares `com.openwaygroup.acme:acme-server:zip` and the file is read
- **THEN** `releasedFiles` holds `entry` `com.openwaygroup.acme:acme-server:zip`, `kind` `MAVEN`, `declared` true, and the folder name the zip uses for it

#### Scenario: A file found through a pattern

- **WHEN** a Maven artifact pattern selects `com.openwaygroup.acme:acme-tools:jar` and the registry does not declare it
- **THEN** its entry has `declared` false

#### Scenario: A file that was not read

- **WHEN** a declared file is `NOT_FOUND`
- **THEN** its entry is listed with `folder` null

#### Scenario: A CHECK report

- **WHEN** a CHECK report is DONE
- **THEN** every entry of `releasedFiles` has `folder` null

### Requirement: Older clients still read the summary

The download endpoint and the zip's layout SHALL NOT change. A client that does not know `releasedFiles` SHALL read the summary as before.

#### Scenario: A client without the field

- **WHEN** a client built before `releasedFiles` reads a summary that has it
- **THEN** it reads the summary without error
