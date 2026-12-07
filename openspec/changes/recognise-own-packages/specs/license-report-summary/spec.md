## Purpose

The ownership settings the service reads at startup. Applies to `license-service.ownership` only; the other startup settings are unchanged.

## ADDED Requirements

### Requirement: Internal names are configured per package type

The service SHALL read `license-service.ownership.internal-names` as a map from package type to name prefixes, empty when unset, and SHALL refuse to start when it has a `maven` key, since `license-service.ownership.internal-groups` is the Maven list.

#### Scenario: Names for two types

- **WHEN** `internal-names` is `{golang: [git.example.com], helm: [observability-suite]}`
- **THEN** the service starts and applies both lists

#### Scenario: Unset

- **WHEN** `internal-names` is not set
- **THEN** the service starts, and only Maven groups, checksum-only files, local Go modules and Gradle's default groups make a library ours

#### Scenario: Maven key

- **WHEN** `internal-names` has the key `maven`
- **THEN** the service does not start, and the error names `license-service.ownership.internal-groups` as the Maven list
