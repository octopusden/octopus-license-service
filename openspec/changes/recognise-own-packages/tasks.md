## 1. Rule A: internal names per package type (Decision 1)

- [ ] 1.1 Write failing unit tests in `OwnershipTest`:
  - [ ] 1.1.1 a `golang` purl whose name starts with a configured name followed by `/` is ours
  - [ ] 1.1.2 a name continuing past the prefix without a boundary (`git.example.community`) is not ours
  - [ ] 1.1.3 an exact module path as the name matches that path and its sub-packages only
  - [ ] 1.1.4 a `cocoapods` purl equal to a configured name is ours
  - [ ] 1.1.5 an `Unrecognized` id `helm://observability-suite:1.0.280` is ours under `helm: [observability-suite]`
  - [ ] 1.1.6 a type with no configured names is not ours (`pkg:npm/left-pad@1.3.0`)
  - [ ] 1.1.7 names of one type never match another type (`golang` names against a `cocoapods` purl)
- [ ] 1.2 Implement:
  - [ ] 1.2.1 `model/OwnershipRules.kt` — `internalNames: Map<String, List<String>>`, empty by default
  - [ ] 1.2.2 `impl/shared/Ownership.kt` — the name of a `Purl` and of an `Unrecognized` id; prefix match with the existing boundary set
- [ ] 1.3 Confirm `:license-inventory:test` passes.

## 2. Rule B: Go modules without a host (Decision 2)

- [ ] 2.1 Write failing unit tests in `OwnershipTest`:
  - [ ] 2.1.1 `../go-commons` and `./tools` are ours
  - [ ] 2.1.2 `go-commons`, `appw`, `command-line-arguments`, `local/pkg/x` (first element without a dot) are ours
  - [ ] 2.1.3 `github.com/prometheus/client_golang`, `golang.org/x/net`, `gopkg.in/yaml.v3` are not ours
  - [ ] 2.1.4 `std` and `stdlib` are not ours
  - [ ] 2.1.5 the rule applies to `golang` only: `pkg:npm/go-commons@1.0.0` is not ours
- [ ] 2.2 Implement in `impl/shared/Ownership.kt`.
- [ ] 2.3 Confirm `:license-inventory:test` passes.

## 3. Rule C: Gradle's default group of the same build (Decision 3)

- [ ] 3.1 Write failing unit tests:
  - [ ] 3.1.1 `OwnershipTest`: a dotless Maven group in the recorded candidates is ours (`nfc_card/hexec`)
  - [ ] 3.1.2 `OwnershipTest`: a dotless group equal to a recorded module artifact is ours (`simicx-tests/message-defs`)
  - [ ] 3.1.3 `OwnershipTest`: a dotless group with no recorded candidate is not ours (`xerces/xmlParserAPIs`)
  - [ ] 3.1.4 `OwnershipTest`: a dotted group equal to a module's group is not ours by this rule
  - [ ] 3.1.5 `LibraryTableTest`: candidates recorded from one file's build make a library found in another file of the same scan ours
  - [ ] 3.1.6 `FileContentReaderTest`: a nested build's modules are recorded, as well as the released file's build
  - [ ] 3.1.7 a module id that is not `g:a:v` records nothing and does not fail the scan
- [ ] 3.2 Implement:
  - [ ] 3.2.1 `impl/shared/OwnershipFacts.kt` — `ownChecksums`, `buildModules`
  - [ ] 3.2.2 `impl/shared/LibraryTable.kt` — `recordBuildModules(build)` keeps whole module ids per scan; `recordCopyInOwnRepository` renamed `recordOwnChecksum`; `libraries()` builds the facts once
  - [ ] 3.2.3 `impl/reading/FileContentReader.kt` — `Visit.collect` records every build it reads
  - [ ] 3.2.4 `impl/shared/Ownership.kt` — `isOurs(id, facts)` replaces `isOurs(id, copyInOwnRepository)`; existing tests moved to the facts
- [ ] 3.3 Confirm `:license-inventory:test` passes.

## 4. Configuration (Decision 5)

- [ ] 4.1 Write failing tests:
  - [ ] 4.1.1 `internal-names` with two types binds and reaches `OwnershipRules`
  - [ ] 4.1.2 unset `internal-names` starts the service with an empty map
  - [ ] 4.1.3 a `maven` key fails startup, and the error names `license-service.ownership.internal-groups`
- [ ] 4.2 Implement:
  - [ ] 4.2.1 `configuration/LicenseServiceProperties.kt` — `OwnershipProperties.internalNames`
  - [ ] 4.2.2 `configuration/LicenseServiceConfig.kt` — validate, pass to `OwnershipRules`
- [ ] 4.3 Document `internal-names` in `application.yaml`'s comment and the README's settings.
- [ ] 4.4 Confirm `:license-service:test` passes.

## 5. Measure against the run of all external components

- [ ] 5.1 Rerun the 32 components whose unknown libraries are ours, against a service with this change and the production `internal-names`; diff their summaries with the saved run.
- [ ] 5.2 Confirm the only moves are `UNKNOWN` → `INTERNAL` for libraries of ours, and no third-party library became `INTERNAL`. Record the numbers here.

## 6. Finalize

- [ ] 6.1 `./gradlew build` and `./gradlew qualityCheck` green.
- [ ] 6.2 Out of scope holds: `isOwnArchive` and the checksum-only rules unchanged (diff of `BuildDependencyReader` and `ChecksumNamer`).
- [ ] 6.3 TD-002 lists this rule change as made, with the measurement of 5.2.
- [ ] 6.4 No company names in code, tests or docs: examples only; real names live in Spring Cloud Config.
