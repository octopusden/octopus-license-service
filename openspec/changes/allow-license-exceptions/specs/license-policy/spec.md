## Purpose

How the license registry's exceptions allow a license for named packages, optionally in named components. Applies to `license-exceptions.yml` and to the verdict it can change; the allowed and hidden lists, synonyms and overrides are unchanged.

## ADDED Requirements

### Requirement: Exceptions are read from the license registry

The service SHALL read `license-exceptions.yml` from the license registry at the policy's commit, as a YAML list of rules. Each rule SHALL have a non-empty `reason`, a non-empty list `licenses`, a non-empty list `packages`, and MAY have a list `components`. A package SHALL be written `pkg:{type}/{name}` or `pkg:{type}/{namespace}/{name}`, without a version, and MAY end with `*`. License names SHALL be read through `merges.txt`, as every other name.

#### Scenario: No exceptions file

- **WHEN** the registry has no `license-exceptions.yml`
- **THEN** the policy has no exceptions and records no problem

#### Scenario: Rule without a reason

- **WHEN** the second rule has no `reason`
- **THEN** that rule is skipped, a problem names it by its position, and the other rules hold

#### Scenario: Package with a version

- **WHEN** a rule lists `pkg:pypi/libcomps@0.1.20`
- **THEN** the rule is skipped and a problem names the package

#### Scenario: Star inside a pattern

- **WHEN** a rule lists `pkg:golang/*/loki`
- **THEN** the rule is skipped and a problem names the package

#### Scenario: Not a list

- **WHEN** the file holds a single map or is not valid YAML
- **THEN** no exception is read and one problem names the file

### Requirement: An exception allows a license that is not allowed

The service SHALL judge a library `ALLOWED` when the policy's verdict would be `NOT_ALLOWED` and a rule matches: its `components` are absent or hold the library's component, one of its `packages` matches the library, and one of the library's canonical license names is among the rule's canonical `licenses`. A pattern ending in `*` SHALL match the library's `pkg:{type}/{namespace}/{name}` (`pkg:{type}/{name}` with an empty namespace) by prefix, any other pattern exactly, case included. The judgement SHALL keep the library's licenses and carry the first matching rule's reason. A library without coordinates SHALL never be excepted.

#### Scenario: Package excepted in every component

- **WHEN** `pkg:pypi/subscription-manager@1.29.40`, found with `GPL-2.0` and `GPL-3.0` in any component, is judged and a rule without `components` names `pkg:pypi/subscription-manager` and `GPL-2.0`
- **THEN** its verdict is `ALLOWED`, its licenses are `GPL-2.0` and `GPL-3.0`, and it carries the rule's reason

#### Scenario: Prefix

- **WHEN** `pkg:golang/github.com/grafana/loki/v3@v3.5.0` with `AGPL-3.0` in `dashboard-plugin` is judged and a rule for `dashboard-plugin` names `pkg:golang/github.com/grafana/*` and `AGPL-3.0`
- **THEN** its verdict is `ALLOWED`

#### Scenario: Other component

- **WHEN** the same library is judged in `other-service`
- **THEN** its verdict is `NOT_ALLOWED`

#### Scenario: License the rule does not name

- **WHEN** a rule names `pkg:pypi/libcomps` and `GPL-2.0-or-later`, and `pkg:pypi/libcomps@0.1.20` was found with `AGPL-3.0`
- **THEN** its verdict is `NOT_ALLOWED`

#### Scenario: Synonym

- **WHEN** `merges.txt` makes `GPLv2` a synonym of `GPL-2.0`, a rule names `GPL-2.0`, and the library was found with `GPLv2`
- **THEN** the rule applies

#### Scenario: Unknown license

- **WHEN** a rule names the package and the library was found with no license
- **THEN** its verdict is `UNKNOWN` and it carries no reason

#### Scenario: Already allowed

- **WHEN** a rule names the package and the library was found with an allowed license
- **THEN** its verdict is `ALLOWED` and it carries no reason

#### Scenario: Override first

- **WHEN** an override gives the library `GPL-2.0` and a rule names the package and `GPL-2.0`
- **THEN** its verdict is `ALLOWED`, it is overridden, and it carries the rule's reason

#### Scenario: Two matching rules

- **WHEN** two rules match the library
- **THEN** it carries the reason of the one written first

#### Scenario: Checksum-only file

- **WHEN** a rule names `pkg:generic/*` and a checksum-only file is judged
- **THEN** no exception applies

## MODIFIED Requirements

### Requirement: Allowed licenses without a text are known

The service SHALL read the text of each license from `licenses.properties` as Java properties: a `licenses/` file in the registry, or an `http`/`https` URL. It SHALL know, for every load, which whitelisted licenses and which licenses named by an exception have neither, and SHALL report them in its log and health details.

#### Scenario: Allowed license with no text

- **WHEN** `MIT` is allowed and `licenses.properties` has no entry for it
- **THEN** the policy lists `MIT` among the licenses without text

#### Scenario: Exception license with no text

- **WHEN** an exception names `AGPL-3.0` and `licenses.properties` has no entry for it
- **THEN** the policy lists `AGPL-3.0` among the licenses without text

#### Scenario: Text at a URL

- **WHEN** `licenses.properties` maps `H2-1.0` to an `http` URL
- **THEN** the policy gives that URL as the text of `H2-1.0`, and `H2-1.0` is not a license without text

#### Scenario: Text lookup ignores case when the exact name is unknown

- **WHEN** `licenses.properties` has `Apache-2.0` and the judged license is `apache-2.0`
- **THEN** the policy gives the `Apache-2.0` text

#### Scenario: Text entry pointing at a missing file

- **WHEN** `licenses.properties` maps `MIT` to `licenses/MIT.txt` and `licenses/` has no such file
- **THEN** the line is a problem and `MIT` is a license without text

#### Scenario: Entries for two synonyms of one license

- **WHEN** `merges.txt` has `CDDL-1.1|CDDL-1.1-GPL-2.0-CPE`, and `licenses.properties` maps both names to different files
- **THEN** the policy gives the `CDDL-1.1` entry's text, and the other entry is a problem
