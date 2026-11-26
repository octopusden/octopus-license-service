## Purpose

The ownership and Artifactory settings the service reads at startup. Applies to `license-service.ownership` and `license-service.cold-artifactory`; the other startup settings are unchanged.

## MODIFIED Requirements

### Requirement: The systems read are configured under the keys every service shares

The service SHALL read the components registry from `components-registry-service.url`, Bitbucket from `bitbucket.host` and `bitbucket.token`, and Artifactory and Xray from `artifactory.url` and `artifactory.token`. It SHALL NOT start without any of them, or without at least one internal group and at least one own repository between `license-service.ownership.own-repositories` and `license-service.ownership.own-repository-prefixes`; the startup error SHALL name the missing setting.

#### Scenario: Missing token

- **WHEN** `artifactory.token` is not set
- **THEN** the service does not start and the error names `artifactory.token`

#### Scenario: Shared URL

- **WHEN** Spring Cloud Config's `application.yml` sets `artifactory.url` for every service
- **THEN** the license service scans through that URL, with nothing set under `license-service`

#### Scenario: Missing internal groups

- **WHEN** `license-service.ownership.internal-groups` is empty
- **THEN** the service does not start and the error names it

#### Scenario: No own repository at all

- **WHEN** both `own-repositories` and `own-repository-prefixes` are empty
- **THEN** the service does not start and the error names `license-service.ownership.own-repositories`

#### Scenario: Only the old prefixes

- **WHEN** only `own-repository-prefixes` is set, to `rnd-`
- **THEN** the service starts with the repository pattern `rnd-*local`

## ADDED Requirements

### Requirement: The cold Artifactory is optional

The service SHALL read a cold Artifactory from `license-service.cold-artifactory.url` and `license-service.cold-artifactory.token`. Without a URL it SHALL start and never ask a cold Artifactory; with a URL and no token it SHALL NOT start, and the error SHALL name `license-service.cold-artifactory.token`.

#### Scenario: Unset

- **WHEN** `cold-artifactory.url` is not set
- **THEN** the service starts, and checksum-only files are looked up in the main Artifactory only

#### Scenario: URL without a token

- **WHEN** `cold-artifactory.url` is set and `cold-artifactory.token` is not
- **THEN** the service does not start and the error names `license-service.cold-artifactory.token`
