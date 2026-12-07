## 1. Own repositories as patterns (Decision 1)

- [x] 1.1 Write failing unit tests:
  - [x] 1.1.1 `OwnershipTest`: `rnd-*-local` matches `rnd-maven-release-local`, not `rnd-maven-remote-cache` or `xrnd-maven-local`
  - [x] 1.1.2 `OwnershipTest`: a pattern without `*` matches that name only
  - [x] 1.1.3 `OwnershipTest`: `.` and other characters in a pattern match themselves (`rnd.x` does not match `rndax`)
  - [x] 1.1.4 config test: `own-repository-prefixes: [rnd-]` gives the pattern `rnd-*local`
  - [x] 1.1.5 config test: both lists set are joined
  - [x] 1.1.6 config test: both empty fails startup, naming `license-service.ownership.own-repositories`
- [x] 1.2 Implement:
  - [x] 1.2.1 `model/OwnershipRules.kt` — `ownRepositories` patterns replace `ownRepositoryPrefixes`
  - [x] 1.2.2 `impl/shared/Ownership.kt` — `isOwnRepository` by pattern
  - [x] 1.2.3 `configuration/LicenseServiceProperties.kt` — `OwnershipProperties.ownRepositories`; `ownRepositoryPrefixes` kept
  - [x] 1.2.4 `configuration/LicenseServiceConfig.kt` — prefixes to patterns, join, require one
- [x] 1.3 Confirm `:license-inventory:test` and `:license-service:test` pass. Green. `own-repository-prefixes` left the list of settings each required alone; one of the two lists is. The parity tests pass their prefixes as `p*local`. (added on review)
- [x] 1.4 A prefix ending in `local`, such as `rnd-maven-local`, also names that repository itself: `p*local` alone needed a second `local`. `OwnershipRules.patternsOfPrefix` maps a prefix for the server and the parity tests; `LicenseServiceConfigTest.prefixEndingInLocal`. (added on review)
- [x] 1.5 A partial overlap counts too: `rnd-maven-loc` names `rnd-maven-local`. Each start of `local` a prefix ends in names the one repository it completes; `LicenseServiceConfigTest.prefixEndingInPartOfLocal`. Red first, then green. (added on review)

## 2. Ownership facts of one scan (Decision 2)

- [x] 2.1 The `.aar` entries are observable only through the `classes.jar` rule, so this was done with section 5: `FileContentReaderTest` reads a released `.aar` and finds its `classes.jar` ours, and a `classes.jar` in a zip not. `FileContentReader.read` records an entry whose stored file ends with `.aar`.
- [x] 2.2 Implement `OwnershipFacts.aarEntries`, recorded in `LibraryTable`. `isOurs` gained `foundIn`, which `LibraryTable` passes per row: the `classes.jar` rule needs where the file was found. (added on review)
- [x] 2.3 Confirm `:license-inventory:test` passes. Green.

## 3. Named after an artifact of ours (Decisions 3, 5)

- [x] 3.1 Write failing unit tests:
  - [x] 3.1.1 `OwnershipTest`: `portal-core-2.4.0.jar` with the module `org.example.portal:portal-core:2.4.0` recorded is ours
  - [x] 3.1.2 `OwnershipTest`: `portal-core-2.4.0-plain.jar` with the same module is ours
  - [x] 3.1.3 `OwnershipTest`: `portal-core-2.3.9.jar` with the same module is not ours
  - [x] 3.1.4 `OwnershipTest`: `portal-core-2.4.0x.jar` is not ours (no boundary after the version)
  - [x] 3.1.5 `OwnershipTest`: a module of a third-party group proves nothing
  - [x] 3.1.6 `ChecksumNamerTest`: a file proven by a module makes no name search; its checksum is looked up first (changed on review)
  - [x] 3.1.6a `ChecksumNamerTest`: `junit-4.13-beta-1.jar` with a module `org.example.portal:junit:4.13` is named `junit:junit:4.13-beta-1` by its checksum copy, not ours. The module match used to skip the lookup. (added on review)
  - [x] 3.1.6b `ChecksumNamerTest`: the same file with its only copy in `generic-remote` at a path that names nothing stays unidentified, with no name search; `OwnershipTest`: `isOurs` no longer matches module names itself, so a name never decides without the lookup. (added on review)
  - [x] 3.1.6c `ChecksumNamerTest`: with the cold Artifactory down, `portal-core-2.4.0.jar` named after our module stays unidentified, with finding `COLD_ARTIFACTORY_UNAVAILABLE`: the failed lookup proves nothing (Decision 5). (added on review)
  - [x] 3.1.7 `ChecksumNamerTest`: the name search runs only after the checksum lookups found no copy that names it or proves it ours
  - [x] 3.1.8 `ChecksumNamerTest`: a name search hit in our repository under an internal group, path ending `{artifactId}/{version}`, records the checksum as ours
  - [x] 3.1.9 `ChecksumNamerTest`: a hit under a vendor group, or in a repository not ours, proves nothing
  - [x] 3.1.10 `ChecksumNamerTest`: one name search per file, with every candidate in it
  - [x] 3.1.11 `ArtifactStoreTest` / `ArtifactoryAdaptersTest`: `byNames` builds one AQL `$or` of `$match` names and maps repo, path and name
  - [x] 3.1.12 `ScanPortsTest`: `byNames` is memoized per scan
  - [x] 3.1.13 `OwnershipTest`: a file that is not a `.jar` is not matched to a module (added on review)
  - [x] 3.1.14 `ChecksumNamerTest`: a stored file whose path is not `{artifactId}/{version}` of a candidate proves nothing; its name must also start with that candidate (added on review)
  - [x] 3.1.15 `ArtifactoryAdaptersTest`: no candidate asks nothing (added on review)
- [x] 3.2 Implement:
  - [x] 3.2.1 `impl/shared/Ownership.kt` — candidates from a file name; match against recorded modules
  - [x] 3.2.2 `impl/port/ArtifactStore.kt` and its Artifactory adapter — `byNames`
  - [x] 3.2.3 `impl/port/ScanPorts.kt` — memoize `byNames`
  - [x] 3.2.4 `impl/completing/ChecksumNamer.kt` — the order of Decision 5
- [x] 3.3 Confirm `:license-inventory:test` passes. Green. `LibraryTable.buildModules` exposes the modules read, so `ChecksumNamer` skips the name search for a file a module proves.

## 4. The cold Artifactory (Decision 4)

- [x] 4.1 Write failing unit tests:
  - [x] 4.1.1 `ChecksumNamerTest`: no copy in the main store, a Maven copy in the cold store → renamed, ours by its internal group
  - [x] 4.1.2 `ChecksumNamerTest`: a cold copy in an own repository → ours, not renamed
  - [x] 4.1.3 `ChecksumNamerTest`: any copy in the main store → the cold store is not asked
  - [x] 4.1.4 `ChecksumNamerTest`: no cold store → nothing else is asked
  - [x] 4.1.5 `ChecksumNamerTest`: an unavailable cold store is asked once, leaves the files checksum-only and gives one `COLD_ARTIFACTORY_UNAVAILABLE` finding (changed on review from failing the scan)
  - [x] 4.1.6 config test: URL without token fails startup, naming `license-service.cold-artifactory.token`
  - [x] 4.1.7 config test: no URL starts the service with no cold store
- [x] 4.2 Implement:
  - [x] 4.2.1 `impl/port/ScanPorts.kt` — `coldStore: ArtifactStore?`, memoized
  - [x] 4.2.2 `impl/adapter/JfrogPorts.kt` — the cold client when its URL is set; `model/ArtifactoryAccess.kt` carries its URL and token through the scanner's public constructor (added on review)
  - [x] 4.2.3 `configuration/LicenseServiceProperties.kt` — `ColdArtifactoryProperties`
  - [x] 4.2.4 `configuration/LicenseServiceConfig.kt` — validate, pass to the scanner
- [x] 4.3 Document `cold-artifactory` and `own-repositories` in `application.yaml`'s comment. The README has no settings section.
- [x] 4.4 Confirm `:license-inventory:test` and `:license-service:test` pass. Green.

## 5. Our Android apps and SDKs (Decision 6)

- [x] 5.1 Write failing unit tests in `OwnershipTest`:
  - [x] 5.1.1 a checksum-only `wallet-app-release.apk` is ours
  - [x] 5.1.2 `classes.jar` found only in released `.aar` files is ours
  - [x] 5.1.3 `classes.jar` found in an `.aar` and a zip is not ours
  - [x] 5.1.4 `classes.jar` with an empty `foundIn` is not ours
  - [x] 5.1.5 a purl named like an apk is not affected
- [x] 5.2 Implement in `impl/shared/Ownership.kt`.
- [x] 5.3 Confirm `:license-inventory:test` passes. Green.

## 6. Measure against the run of all external components

- [ ] 6.1 Rerun the components with own-module, own-repository, own-name and app rows against a service with this change, the production `own-repositories` and the cold Artifactory; diff their summaries with the saved run.
- [ ] 6.2 Confirm the only moves are `UNIDENTIFIED` → `INTERNAL` or a rename, and that no file under a third-party group became ours. Record per rule how many of the 304 rows moved, the cold hits among the 217 own-name rows included.

## 7. Finalize

- [x] 7.1 `./gradlew build` and `./gradlew qualityCheck` green: 784 tests. `parityTest` compiled, not run: it needs the systems named in `PrototypeParityTest`.
- [x] 7.2 Out of scope holds: no name match without the version (tests 3.1.3, 3.1.4); a `classes.jar` in a zip stays unidentified (5.1.3); `isOwnArchive` unchanged (`BuildDependencyReader` has no diff).
- [ ] 7.3 After 6.2: TD-002 lists these rules as departures from the prototype, with the measurement of 6.2.
- [x] 7.4 No company or repository names of ours in code, tests or docs: examples only; real patterns live in Spring Cloud Config. Checked by grep of the diff.

## 8. A Maven layout names the file before our repositories make it ours (Decision 5, added on review)

- [x] 8.1 Write failing unit tests in `ChecksumNamerTest`:
  - [x] 8.1.1 a vendor jar stored in our repository at `com/vendor/hsm-provider/7.4` is named `pkg:maven/com.vendor/hsm-provider@7.4`, not ours
  - [x] 8.1.2 a copy of ours in our repository at `org/example/parser/1.2` names the file `pkg:maven/org.example/parser@1.2`, ours by its group (`oursByRepository` changed: it now stores its copy at a path that names nothing)
  - [x] 8.1.3 copies under an internal group and under another group: the other name wins, whatever the answer order
- [x] 8.2 Implement in `impl/completing/ChecksumNamer.kt`: rename by a Maven layout first, the outside name preferred; a copy in our repositories decides only when no copy names the file.
- [x] 8.3 Confirm `:license-inventory:test` passes.
- [ ] 8.4 Rerun with 6.1 and count the files that move from ours to a third-party id: vendor jars our repositories held by checksum.

## 9. Lookups that cannot answer (Decisions 4, 5 and 7, added on review)

- [x] 9.1 Write failing unit tests:
  - [x] 9.1.1 `ChecksumNamerTest`: a name search Artifactory cannot answer is tried once, leaves the jars unidentified and gives one `NAME_SEARCH_UNAVAILABLE` finding
  - [x] 9.1.2 `ChecksumNamerTest`: with the name search down, a jar named after our module is still ours
  - [x] 9.1.3 `ArtifactoryAdaptersTest`: the cold Artifactory's store fails as `cold Artifactory`, not `Artifactory`
  - [x] 9.1.4 `IdentificationRuleTest`: each of the two findings gives one `OWNERSHIP_UNCHECKED`, `"{subject}: {detail}"`
  - [x] 9.1.5 `TrustReasonCodeTest`: `OWNERSHIP_UNCHECKED` is `MEDIUM`; thirteen codes
- [x] 9.2 Implement: `FindingCode.NAME_SEARCH_UNAVAILABLE`; the name search caught in `ChecksumNamer`; `ArtifactoryArtifactStore` takes the system name, `JfrogPorts` gives the cold one `JfrogCalls.COLD_ARTIFACTORY`; `TrustReasonCode.OWNERSHIP_UNCHECKED` from `IdentificationRule`; the trust parity check excuses both findings.
- [x] 9.3 Confirm `./gradlew build qualityCheck compileParityTestKotlin` passes. Green.
- [x] 9.4 Spec drift fixed on the way: "Cold Artifactory not asked when the main one has a copy" said the name search runs; since a copy anywhere rules the name matches out, it does not.
