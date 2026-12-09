## Purpose

What a finished license report's summary says about libraries allowed by an exception of the license registry. Counting and listing violations are unchanged.

## ADDED Requirements

### Requirement: The summary lists every library allowed by an exception

A `DONE` report's summary SHALL carry `exceptions`, never null: each counted third-party library allowed by an exception, sorted by id, with its id as written by the inventory, its canonical license names, the exception's reason and the entries of the released files it was found in, sorted. Such a library SHALL be counted as `ALLOWED` and SHALL NOT be a violation.

#### Scenario: Excepted library

- **WHEN** `pkg:pypi/libcomps@0.1.20` is allowed by an exception and was found in `org.example:solution-image:docker`
- **THEN** `exceptions` lists it with `GPL-2.0-or-later`, the reason and that file, and `libraryCounts[ALLOWED]` counts it

#### Scenario: No exception applied

- **WHEN** no library was allowed by an exception
- **THEN** `exceptions` is empty

### Requirement: The runner names what exceptions allowed

The runner SHALL log, for a report whose summary lists exceptions, one line per reason with the number of libraries it allowed, and SHALL NOT fail on them.

#### Scenario: Two reasons

- **WHEN** one reason allowed 12 libraries and another 2
- **THEN** the log has two lines, one per reason with its count, and the build outcome is unchanged
