## 1. Own repositories as patterns (Decision 1)

- [ ] 1.1 Write failing unit tests:
  - [ ] 1.1.1 `OwnershipTest`: `rnd-*-local` matches `rnd-maven-release-local`, not `rnd-maven-remote-cache` or `xrnd-maven-local`
  - [ ] 1.1.2 `OwnershipTest`: a pattern without `*` matches that name only
  - [ ] 1.1.3 `OwnershipTest`: `.` and other characters in a pattern match themselves (`rnd.x` does not match `rndax`)
  - [ ] 1.1.4 config test: `own-repository-prefixes: [rnd-]` gives the pattern `rnd-*local`
  - [ ] 1.1.5 config test: both lists set are joined
  - [ ] 1.1.6 config test: both empty fails startup, naming `license-service.ownership.own-repositories`
- [ ] 1.2 Implement:
  - [ ] 1.2.1 `model/OwnershipRules.kt` — `ownRepositories` patterns replace `ownRepositoryPrefixes`
  - [ ] 1.2.2 `impl/shared/Ownership.kt` — `isOwnRepository` by pattern
  - [ ] 1.2.3 `configuration/LicenseServiceProperties.kt` — `OwnershipProperties.ownRepositories`; `ownRepositoryPrefixes` kept
  - [ ] 1.2.4 `configuration/LicenseServiceConfig.kt` — prefixes to patterns, join, require one
- [ ] 1.3 Confirm `:license-inventory:test` and `:license-service:test` pass.

## 2. Ownership facts of one scan (Decision 2)

- [ ] 2.1 Write a failing `LibraryTableTest`: the `.aar` released file entries reach `OwnershipFacts.aarEntries`.
- [ ] 2.2 Implement `OwnershipFacts.aarEntries`, recorded in `LibraryTable`.
- [ ] 2.3 Confirm `:license-inventory:test` passes.

## 3. Named after an artifact of ours (Decisions 3, 5)

- [ ] 3.1 Write failing unit tests:
  - [ ] 3.1.1 `OwnershipTest`: `portal-core-2.4.0.jar` with the module `org.example.portal:portal-core:2.4.0` recorded is ours
  - [ ] 3.1.2 `OwnershipTest`: `portal-core-2.4.0-plain.jar` with the same module is ours
  - [ ] 3.1.3 `OwnershipTest`: `portal-core-2.3.9.jar` with the same module is not ours
  - [ ] 3.1.4 `OwnershipTest`: `portal-core-2.4.0x.jar` is not ours (no boundary after the version)
  - [ ] 3.1.5 `OwnershipTest`: a module of a third-party group proves nothing
  - [ ] 3.1.6 `ChecksumNamerTest`: a file proven by a module makes no Artifactory call
  - [ ] 3.1.7 `ChecksumNamerTest`: the name search runs only after the checksum lookups found no copy that names it or proves it ours
  - [ ] 3.1.8 `ChecksumNamerTest`: a name search hit in our repository under an internal group, path ending `{artifactId}/{version}`, records the checksum as ours
  - [ ] 3.1.9 `ChecksumNamerTest`: a hit under a vendor group, or in a repository not ours, proves nothing
  - [ ] 3.1.10 `ChecksumNamerTest`: one name search per file, with every candidate in it
  - [ ] 3.1.11 `ArtifactStoreTest` / `ArtifactoryAdaptersTest`: `byNames` builds one AQL `$or` of `$match` names and maps repo, path and name
  - [ ] 3.1.12 `ScanPortsTest`: `byNames` is memoized per scan
- [ ] 3.2 Implement:
  - [ ] 3.2.1 `impl/shared/Ownership.kt` — candidates from a file name; match against recorded modules
  - [ ] 3.2.2 `impl/port/ArtifactStore.kt` and its Artifactory adapter — `byNames`
  - [ ] 3.2.3 `impl/port/ScanPorts.kt` — memoize `byNames`
  - [ ] 3.2.4 `impl/completing/ChecksumNamer.kt` — the order of Decision 5
- [ ] 3.3 Confirm `:license-inventory:test` passes.

## 4. The cold Artifactory (Decision 4)

- [ ] 4.1 Write failing unit tests:
  - [ ] 4.1.1 `ChecksumNamerTest`: no copy in the main store, a Maven copy in the cold store → renamed, ours by its internal group
  - [ ] 4.1.2 `ChecksumNamerTest`: a cold copy in an own repository → ours, not renamed
  - [ ] 4.1.3 `ChecksumNamerTest`: any copy in the main store → the cold store is not asked
  - [ ] 4.1.4 `ChecksumNamerTest`: no cold store → nothing else is asked
  - [ ] 4.1.5 `ChecksumNamerTest`: an unavailable cold store fails the scan with `InventorySourceUnavailableException`
  - [ ] 4.1.6 config test: URL without token fails startup, naming `license-service.cold-artifactory.token`
  - [ ] 4.1.7 config test: no URL starts the service with no cold store
- [ ] 4.2 Implement:
  - [ ] 4.2.1 `impl/port/ScanPorts.kt` — `coldStore: ArtifactStore?`, memoized
  - [ ] 4.2.2 `impl/adapter/JfrogPorts.kt` — the cold client when its URL is set
  - [ ] 4.2.3 `configuration/LicenseServiceProperties.kt` — `ColdArtifactoryProperties`
  - [ ] 4.2.4 `configuration/LicenseServiceConfig.kt` — validate, pass to the scanner
- [ ] 4.3 Document `cold-artifactory` and `own-repositories` in `application.yaml`'s comment and the README's settings.
- [ ] 4.4 Confirm `:license-inventory:test` and `:license-service:test` pass.

## 5. Our Android apps and SDKs (Decision 6)

- [ ] 5.1 Write failing unit tests in `OwnershipTest`:
  - [ ] 5.1.1 a checksum-only `wallet-app-release.apk` is ours
  - [ ] 5.1.2 `classes.jar` found only in released `.aar` files is ours
  - [ ] 5.1.3 `classes.jar` found in an `.aar` and a zip is not ours
  - [ ] 5.1.4 `classes.jar` with an empty `foundIn` is not ours
  - [ ] 5.1.5 a purl named like an apk is not affected
- [ ] 5.2 Implement in `impl/shared/Ownership.kt`.
- [ ] 5.3 Confirm `:license-inventory:test` passes.

## 6. Measure against the run of all external components

- [ ] 6.1 Rerun the components with own-module, own-repository, own-name and app rows against a service with this change, the production `own-repositories` and the cold Artifactory; diff their summaries with the saved run.
- [ ] 6.2 Confirm the only moves are `UNIDENTIFIED` → `INTERNAL` or a rename, and that no file under a third-party group became ours. Record per rule how many of the 304 rows moved, the cold hits among the 217 own-name rows included.

## 7. Finalize

- [ ] 7.1 `./gradlew build` and `./gradlew qualityCheck` green.
- [ ] 7.2 Out of scope holds: no name match without the version (tests 3.1.3, 3.1.4); a `classes.jar` in a zip stays unidentified (5.1.3); `isOwnArchive` unchanged.
- [ ] 7.3 TD-002 lists these rules as departures from the prototype, with the measurement of 6.2.
- [ ] 7.4 No company or repository names of ours in code, tests or docs: examples only; real patterns live in Spring Cloud Config.
