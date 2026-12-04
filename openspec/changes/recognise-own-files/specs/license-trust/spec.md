## Purpose

Which trust reason a lookup for our own files gives when Artifactory could not answer it. Applies to the component's reasons only.

## ADDED Requirements

### Requirement: A lookup for our own files that could not answer lowers trust

Each `COLD_ARTIFACTORY_UNAVAILABLE` or `NAME_SEARCH_UNAVAILABLE` finding of the scan SHALL give the component `OWNERSHIP_UNCHECKED` (`MEDIUM`), with the detail `"{subject}: {detail}"`. No released file SHALL be graded for it: the finding names the lookup, not a file.

#### Scenario: Cold Artifactory down

- **WHEN** the scan found `COLD_ARTIFACTORY_UNAVAILABLE` for `cold Artifactory`, "cold Artifactory could not answer items: 503"
- **THEN** the component has `OWNERSHIP_UNCHECKED` with that subject and detail, and is at most `MEDIUM`

#### Scenario: Name search down

- **WHEN** the scan found `NAME_SEARCH_UNAVAILABLE` for `Artifactory`
- **THEN** the component has `OWNERSHIP_UNCHECKED`, and is at most `MEDIUM`
