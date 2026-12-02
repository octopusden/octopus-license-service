## Purpose

Which coordinates a counted library is judged with. Applies to the call to the license policy; scopes and the order of verdicts are unchanged.

## MODIFIED Requirements

### Requirement: Every other library is judged by the license policy

The service SHALL give every other counted library the license policy's verdict (`ALLOWED`, `NOT_ALLOWED` or `UNKNOWN`) on the licenses the inventory found for it, passing the library's coordinates so that the registry's override applies. A purl's coordinates SHALL be its type, its name split at the last `/` into namespace and name (an empty namespace without a `/`), and its version up to a `?` or `#`; an id `type://…` with at least one `:` after `://` SHALL take its namespace up to the first `:` (an empty namespace with a single `:`), its version after the last `:`, and its name between; any other id SHALL have no coordinates. Every counted library SHALL carry the policy's canonical license names and whether an override applied, whatever its verdict.

#### Scenario: Allowed through a synonym

- **WHEN** `pkg:maven/org.springframework/spring-core@6.1.4` was found with `The Apache Software License, Version 2.0`, a synonym of the allowed `Apache-2.0`
- **THEN** its verdict is `ALLOWED` and its license is `Apache-2.0`

#### Scenario: Override

- **WHEN** `pkg:maven/org.example/sample-lib@1.5` was found with `GPL-3.0` and the registry overrides `org.example--sample-lib--[1.0,2.0)` with `MIT`
- **THEN** its verdict is `ALLOWED`, its license is `MIT` and it is overridden

#### Scenario: No license

- **WHEN** `pkg:npm/left-pad@1.3.0` was found with no license, and no override applies
- **THEN** its verdict is `UNKNOWN`

#### Scenario: Override of a C/C++ library

- **WHEN** `cpp://apache:http_server:2.4.71` was found with no license and the registry overrides `cpp--apache--http_server--[2.4,3)` with `Apache-2.0`
- **THEN** its verdict is `ALLOWED`, its license is `Apache-2.0` and it is overridden

#### Scenario: Override of a Go module

- **WHEN** `pkg:golang/github.com/pkg/browser@v0.0.0-20240102092130-5ac0b6a4141c` was found with no license and the registry overrides `golang--github.com/pkg--browser--v0.0.0-20240102092130-5ac0b6a4141c` with `BSD-2-Clause`
- **THEN** its verdict is `ALLOWED` and it is overridden

#### Scenario: Purl with qualifiers

- **WHEN** `pkg:npm/left-pad@1.3.0?vcs_url=x` is judged and the registry overrides `npm----left-pad--1.3.0`
- **THEN** the override applies

#### Scenario: Id without a namespace

- **WHEN** `helm://observability-suite:1.0.280` was found and the registry overrides `helm----observability-suite--1.0.280` with `MIT`
- **THEN** the override applies

#### Scenario: Id without coordinates

- **WHEN** `helm://observability-suite`, without a version, or a checksum-only id is judged
- **THEN** no override applies to it

#### Scenario: Internal library with an override

- **WHEN** a library marked ours matches an override
- **THEN** its verdict is `INTERNAL` and it is overridden
