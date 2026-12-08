## Purpose

Which licenses require their libraries' copyright holders, and which their libraries' `NOTICE` files, as the license registry lists them. It governs only the lists and how a name is matched against them; finding the notices is `license-copyright-notices`, writing them is `license-files`.

## ADDED Requirements

### Requirement: The licenses that require holders or NOTICE files are read from the registry

The service SHALL read `licenses-copyright.txt` and `licenses-notice-file.txt` from the root of the license registry, at the same commit as the other registry files, one license name per line, ignoring blank lines and lines starting with `#`. A license SHALL require its holders when its canonical name is the canonical name of a license on `licenses-copyright.txt`, and its NOTICE file when it is on `licenses-notice-file.txt`. A license MAY be on both.

#### Scenario: A listed license

- **WHEN** `licenses-copyright.txt` lists `MIT`
- **THEN** `MIT` requires its holders and not its NOTICE file

#### Scenario: Apache

- **WHEN** `licenses-notice-file.txt` lists `Apache-2.0` and `licenses-copyright.txt` doesn't
- **THEN** `Apache-2.0` requires its NOTICE file and not its holders

#### Scenario: A synonym

- **WHEN** `licenses-copyright.txt` lists `CDDL-1.0` and `merges.txt` merges `CDDL-1.0-GPL-2.0` into `CDDL-1.0`
- **THEN** `CDDL-1.0-GPL-2.0` requires its holders

#### Scenario: Another case

- **WHEN** `licenses-copyright.txt` lists `mit` and the whitelist names `MIT`
- **THEN** `MIT` requires its holders

### Requirement: An absent list requires nothing

The service SHALL treat an absent or empty `licenses-copyright.txt` or `licenses-notice-file.txt` as listing no license, and SHALL NOT record either as a policy problem.

#### Scenario: Both files are absent

- **WHEN** the registry has neither file
- **THEN** no license requires holders or a NOTICE file, the policy loads, and its problems mention neither file

#### Scenario: A file with only comments

- **WHEN** `licenses-copyright.txt` holds only `# licenses whose holders ship with the text`
- **THEN** no license requires its holders
