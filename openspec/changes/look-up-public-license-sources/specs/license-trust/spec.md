## Purpose

How far a component version's licenses can be trusted when some come only from a public registry that answers for the latest version, not the version shipped.

## ADDED Requirements

### Requirement: Licenses only for the latest version lower trust

A third-party library whose only license source is `PUBLIC_REGISTRY_LATEST` has a license that may not be its version's. When such libraries cross the threshold of `UNKNOWN_LICENSES` (at least 5, and at least 10% of the third-party libraries), the component SHALL be given `LICENSE_NOT_FOR_THIS_VERSION` at `MEDIUM`. The same threshold SHALL apply to each released file over its own third-party libraries, as for `UNKNOWN_LICENSES`.

A library that has any other source as well, or whose license comes from `PUBLIC_REGISTRY`, SHALL NOT be counted.

#### Scenario: Dart app

- **WHEN** 5 of a component's 50 third-party libraries have licenses only from pub.dev
- **THEN** the component has `LICENSE_NOT_FOR_THIS_VERSION` with the detail `5 of 50 outside libraries have a license only for their latest version`, and its level is at most `MEDIUM`

#### Scenario: Confirmed by another source

- **WHEN** a library has `MIT` from pub.dev and `MIT` from Xray's binary scan
- **THEN** it is not counted

#### Scenario: Below the threshold

- **WHEN** 4 of 49 third-party libraries have licenses only from pub.dev
- **THEN** no `LICENSE_NOT_FOR_THIS_VERSION` is given
