## Purpose

How an override in the license registry applies to a library. Applies to `thirdparty-licenses.properties`; reading the other registry files and judging license names are unchanged.

## MODIFIED Requirements

### Requirement: Malformed registry lines are skipped and reported

The service SHALL skip a malformed override or license text line, keep the rest of the policy, and list each skipped line among the policy's problems. An override key is malformed when it does not split on `--` into three parts (`group--artifact--version`) or four parts (`type--namespace--name--version`), when its type, name or version is empty, when it has four parts of type `maven`, or when its version range cannot be read. A properties file that cannot be read at all, such as one with a malformed `\u` escape, SHALL make the registry invalid instead: the load fails and the policy before it stays.

#### Scenario: Override key without a version

- **WHEN** `thirdparty-licenses.properties` holds `org.example--sample-lib=MIT`
- **THEN** that line is a problem and every other override applies

#### Scenario: Unparseable version range

- **WHEN** an override's version is `[1.0,`
- **THEN** that line is a problem and the load succeeds

#### Scenario: Five parts

- **WHEN** `thirdparty-licenses.properties` holds `cpp--apache--http_server--2.4.71--x=Apache-2.0`
- **THEN** that line is a problem and every other override applies

#### Scenario: Maven written with four parts

- **WHEN** `thirdparty-licenses.properties` holds `maven--org.example--sample-lib--1.5=MIT`
- **THEN** that line is a problem, naming `group--artifact--version` as the Maven form

#### Scenario: Malformed unicode escape

- **WHEN** `thirdparty-licenses.properties` or `licenses.properties` holds a malformed `\u` escape
- **THEN** the load fails as an invalid registry, and no policy is produced from it

#### Scenario: Missing file other than the whitelist

- **WHEN** the registry has no `merges.txt`
- **THEN** it is read as empty, it is a problem, and the load succeeds

## REMOVED Requirements

### Requirement: An override replaces the licenses of a Maven library

Replaced by "An override replaces the licenses of a library of any package type", which keeps every Maven rule and adds the four-part key.

## ADDED Requirements

### Requirement: An override replaces the licenses of a library of any package type

The service SHALL apply overrides before anything else, reading `thirdparty-licenses.properties` as Java properties. A three-part key SHALL apply to Maven libraries by group and artifact; a four-part key SHALL apply to libraries of its type by namespace and name. Among the entries that apply and whose version equals the library's version as written, or whose version range holds it, the one with the greatest key in sorted order SHALL replace the licenses found, as the license plugins' last match does. An entry with an empty value SHALL be ignored. A library judged without coordinates SHALL get no override.

#### Scenario: Version in the range

- **WHEN** the override is `org.example--sample-lib--[1.0,2.0)=MIT` and the library is `org.example:sample-lib:1.5` found with `GPL-3.0`
- **THEN** the judgement uses `MIT`, says the licenses were overridden, and is `ALLOWED`

#### Scenario: Version outside the range

- **WHEN** the same override and the library is `org.example:sample-lib:2.1` found with `GPL-3.0`
- **THEN** the judgement uses `GPL-3.0` and is `NOT_ALLOWED`

#### Scenario: Single version

- **WHEN** the override is `org.example--sample-lib--1.5=MIT`
- **THEN** it applies to `1.5` only, not to `1.5.0` or `1.5.1`

#### Scenario: Single version with letters

- **WHEN** the override is `org.example--sample-lib--1.6R1=MIT`
- **THEN** it applies to `1.6R1`, and not to `1.7R2`, whose numbers a range comparison would match

#### Scenario: Several licenses in one override

- **WHEN** the override's value is `MIT|Apache-2.0`
- **THEN** the judgement uses both

#### Scenario: Two entries match

- **WHEN** both `org.example--sample-lib--[1.0,2.0)=MIT` and `org.example--sample-lib--[1.5,1.6)=Apache-2.0` hold `1.5`
- **THEN** the judgement uses `Apache-2.0`, the entry with the greater key

#### Scenario: Empty override value

- **WHEN** the only matching override is `org.example--sample-lib--1.5=`
- **THEN** the licenses found are kept and the line is not a problem

#### Scenario: C/C++ library in a range

- **WHEN** the override is `cpp--apache--http_server--[2.4,3)=Apache-2.0` and the library is type `cpp`, namespace `apache`, name `http_server`, version `2.4.71`, found with no license
- **THEN** the judgement uses `Apache-2.0`, is overridden and `ALLOWED`

#### Scenario: Go module at an exact version

- **WHEN** the override is `golang--github.com/pkg--browser--v0.0.0-20240102092130-5ac0b6a4141c=BSD-2-Clause` and the library is type `golang`, namespace `github.com/pkg`, name `browser`, at that version
- **THEN** the judgement uses `BSD-2-Clause`

#### Scenario: Package without a namespace

- **WHEN** the override is `npm----left-pad--1.3.0=MIT` and the library is type `npm`, empty namespace, name `left-pad`, version `1.3.0`
- **THEN** the judgement uses `MIT`

#### Scenario: Same name, other type

- **WHEN** the override is `npm----left-pad--1.3.0=MIT` and the library is type `pypi`, name `left-pad`, version `1.3.0`
- **THEN** no override applies

#### Scenario: Maven key never applies to another type

- **WHEN** the override is `apache--http_server--2.4.71=Apache-2.0` and the library is type `cpp`, namespace `apache`, name `http_server`, version `2.4.71`
- **THEN** no override applies

#### Scenario: Library without coordinates

- **WHEN** a library is judged without coordinates
- **THEN** no override applies
