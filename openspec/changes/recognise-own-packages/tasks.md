## 1. Rule A: internal names per package type (Decision 1)

- [x] 1.1 Write failing unit tests in `OwnershipTest`:
  - [x] 1.1.1 a `golang` purl whose name starts with a configured name followed by `/` is ours
  - [x] 1.1.2 a name continuing past the prefix without a boundary (`git.example.community`) is not ours
  - [x] 1.1.3 an exact module path as the name matches that path and its sub-packages only
  - [x] 1.1.4 a `cocoapods` purl equal to a configured name is ours
  - [x] 1.1.5 an `Unrecognized` id `helm://observability-suite:1.0.280` is ours under `helm: [observability-suite]`
  - [x] 1.1.6 a type with no configured names is not ours (`pkg:npm/left-pad@1.3.0`)
  - [x] 1.1.7 names of one type never match another type (`golang` names against a `cocoapods` purl)
    - Found while doing section 2: the first example, `pkg:golang/AuthenticationSdk`, is ours by rule B (no dot). Changed to `AuthenticationSdk.io/core`, which only a leak of the `cocoapods` names would match.
- [x] 1.2 Implement:
  - [x] 1.2.1 `model/OwnershipRules.kt` — `internalNames: Map<String, List<String>>`, empty by default
  - [x] 1.2.2 `impl/shared/Ownership.kt` — the name of a `Purl` and of an `Unrecognized` id; prefix match with the existing boundary set
- [x] 1.3 Confirm `:license-inventory:test` passes. Green.

## 2. Rule B: Go modules without a host (Decision 2)

- [x] 2.1 Write failing unit tests in `OwnershipTest`:
  - [x] 2.1.1 `../shared-lib` and `./tools` are ours
  - [x] 2.1.2 `shared-lib`, `local-tool`, `command-line-arguments`, `local/pkg/x` (first element without a dot) are ours
  - [x] 2.1.3 `github.com/prometheus/client_golang`, `golang.org/x/net`, `gopkg.in/yaml.v3` are not ours
  - [x] 2.1.4 `std` and `stdlib` are not ours
  - [x] 2.1.5 the rule applies to `golang` only: `pkg:npm/shared-lib@1.0.0` is not ours
- [x] 2.2 Implement in `impl/shared/Ownership.kt`.
- [x] 2.3 Confirm `:license-inventory:test` passes. Green.
- [x] 2.4 A purl without a version parses as `Unrecognized`, which needed `://`, so neither rule saw it: `pkg:cocoapods/AuthenticationSdk` and `pkg:golang/./tools` were not ours. The name is now read from the purl text; `OwnershipTest.internalNameWithoutVersion`, `goWithoutHost`. Red first, then green. (added on review)
- [x] 2.5 A scoped npm purl without a version, `pkg:npm/@ex/ui`, came out with an empty name: its scope's `@` was read as the version's. Only an `@` past the first character starts the version now; `OwnershipTest.internalNameWithoutVersion`. Red first, then green. (added on review)
- [x] 2.6 An SBOM purl with an encoded `@` in its subpath, `pkg:npm/%40ex/ui#src%40main`, parsed with `@ex/ui#src` as its name. `CycloneDxParser` now drops the subpath with the qualifiers, before decoding; `CycloneDxParserTest.subpathDropped`. Red first, then green. (added on review)

## 3. Rule C: Gradle's default group of the same build (Decision 3)

- [x] 3.1 Write failing unit tests:
  - [x] 3.1.1 `OwnershipTest`: a dotless Maven group in the recorded candidates is ours (`nfc_card/hexec`)
  - [x] 3.1.2 `OwnershipTest`: a dotless group equal to a recorded module artifact is ours (`simicx-tests/message-defs`)
  - [x] 3.1.3 `OwnershipTest`: a dotless group with no recorded candidate is not ours (`xerces/xmlParserAPIs`)
  - [x] 3.1.4 `OwnershipTest`: a dotted group equal to a module's group is not ours by this rule
  - [x] 3.1.7 `OwnershipTest`: a dotless group equal to a module's group or artifact at another version is not ours (added on review)
  - [x] 3.1.5 `LibraryTableTest`: candidates recorded from one file's build make a library found in another file of the same scan ours
  - [x] 3.1.6 `FileContentReaderTest`: a nested build's modules are recorded, as well as the released file's build
  - [x] 3.1.7 a module id that is not `g:a:v` records nothing and does not fail the scan
- [x] 3.2 Implement:
  - [x] 3.2.1 `impl/shared/OwnershipFacts.kt` — `ownChecksums`, `buildModules`
  - [x] 3.2.2 `impl/shared/LibraryTable.kt` — `recordBuildModules(build)` keeps whole module ids per scan; `recordCopyInOwnRepository` renamed `recordOwnChecksum`; `libraries()` builds the facts once
  - [x] 3.2.3 `impl/reading/FileContentReader.kt` — `Visit.collect` records every build it reads
  - [x] 3.2.4 `impl/shared/Ownership.kt` — `isOurs(id, facts)` replaces `isOurs(id, copyInOwnRepository)`; existing tests moved to the facts
- [x] 3.3 Confirm `:license-inventory:test` passes. Green. 3.2.4 was done first, as a refactor of its own with the suite green; the `asked` assertions of `OwnershipTest` went with the lambda, as facts are data, not calls.
- [x] 3.4 A build is recorded as soon as it is known, before an inner archive without libraries is set aside: its modules are still ours. (added on review)

## 4. Configuration (Decision 5)

- [x] 4.1 Write failing tests:
  - [x] 4.1.1 `internal-names` with two types binds and reaches `OwnershipRules`
  - [x] 4.1.2 unset `internal-names` starts the service with an empty map
  - [x] 4.1.3 a `maven` key fails startup, and the error names `license-service.ownership.internal-groups`
- [x] 4.2 Implement:
  - [x] 4.2.1 `configuration/LicenseServiceProperties.kt` — `OwnershipProperties.internalNames`
  - [x] 4.2.2 `configuration/OwnershipConfig.kt` — `OwnershipRules` as a bean of its own, validated there; the scanner takes it. Split from `LicenseServiceConfig`, which passed detekt's function limit, and so the tests can read the rules. (added on review)
- [x] 4.3 Document `internal-names` in `application.yaml`'s comment. The README has no settings section; `FoundLibrary.ours` KDoc updated instead.
- [x] 4.4 Confirm `:license-service:test` passes. Green.

## 5. Measure against the run of all external components

- [ ] 5.1 Rerun the 32 components whose unknown libraries are ours, against a service with this change and the production `internal-names`; diff their summaries with the saved run.
- [ ] 5.2 Confirm the only moves are `UNKNOWN` → `INTERNAL` for libraries of ours, and no third-party library became `INTERNAL`. Record the numbers here.

## 6. Finalize

- [x] 6.1 `./gradlew build` and `./gradlew qualityCheck` green: 623 engine and 123 server tests. `parityTest` not run: it needs the systems named in `PrototypeParityTest`.
- [x] 6.2 Out of scope holds: `isOwnArchive` and the checksum-only rules unchanged. `BuildDependencyReader` has no diff; `ChecksumNamer`'s only change is the rename to `recordOwnChecksum`.
- [ ] 6.3 After 5.2: TD-002 lists this rule change as made, with the measurement of 5.2.
- [x] 6.4 No company names in code, tests or docs: examples only; real names live in Spring Cloud Config. Checked by grep of the diff.
