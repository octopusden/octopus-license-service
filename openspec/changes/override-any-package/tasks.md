## 1. Coordinates of any package (Decisions 1, 4)

- [ ] 1.1 Write failing unit tests in `LicensePolicyOverrideTest`:
  - [ ] 1.1.1 every existing Maven scenario, through `PackageCoordinates` of type `maven`
  - [ ] 1.1.2 a `cpp` range override applies to `2.4.71`, not to `3.0`
  - [ ] 1.1.3 a `golang` exact override applies to that version only
  - [ ] 1.1.4 an empty namespace matches an empty namespace only
  - [ ] 1.1.5 same namespace and name, other type: no override
  - [ ] 1.1.6 a three-part key never applies to a non-Maven library
  - [ ] 1.1.7 a version `versions-api` cannot read matches an exact key and no range
- [ ] 1.2 Implement:
  - [ ] 1.2.1 `model/PackageCoordinates.kt` — replaces the policy's `MavenCoordinates`
  - [ ] 1.2.2 `model/OverrideRule.kt` — `type`, `namespace`, `name`
  - [ ] 1.2.3 `model/LicensePolicy.kt` — `judge` and `overrideFor` take `PackageCoordinates`
- [ ] 1.3 Confirm `:license-policy-registry:test` passes.

## 2. Four-part keys (Decision 2)

- [ ] 2.1 Write failing unit tests in `LicenseRegistryParserTest`:
  - [ ] 2.1.1 `cpp--apache--http_server--[2.4,3)` reads as type `cpp`, namespace `apache`, name `http_server`, a range
  - [ ] 2.1.2 `npm----left-pad--1.3.0` reads with an empty namespace
  - [ ] 2.1.3 a three-part key reads as type `maven`, as today
  - [ ] 2.1.4 two or five parts are problems
  - [ ] 2.1.5 an empty type, name or version is a problem
  - [ ] 2.1.6 `maven--org.example--sample-lib--1.5` is a problem naming `group--artifact--version`
  - [ ] 2.1.7 an unreadable range in a four-part key is a problem
- [ ] 2.2 Implement in `impl/parser/LicenseRegistryParser.kt`.
- [ ] 2.3 Confirm `:license-policy-registry:test` passes.

## 3. Splitting a library (Decision 3)

- [ ] 3.1 Write failing unit tests in `LibraryJudgeTest`:
  - [ ] 3.1.1 `pkg:maven/org.example/sample-lib@1.5` → `maven`, `org.example`, `sample-lib`, `1.5`
  - [ ] 3.1.2 `pkg:golang/github.com/pkg/browser@v0.0.0-…` → namespace `github.com/pkg`, name `browser`
  - [ ] 3.1.3 `pkg:npm/left-pad@1.3.0` → empty namespace
  - [ ] 3.1.4 `pkg:npm/left-pad@1.3.0?vcs_url=x` → version `1.3.0`
  - [ ] 3.1.5 `cpp://apache:http_server:2.4.71` → `cpp`, `apache`, `http_server`, `2.4.71`
  - [ ] 3.1.6 `cpp://http_server:2.4.71`, `helm://observability-suite:1.0.280` and a checksum-only id → no coordinates
  - [ ] 3.1.7 an overridden `cpp` library is `ALLOWED` and overridden; an internal one stays `INTERNAL`
- [ ] 3.2 Implement in `evaluation/impl/LibraryJudge.kt`.
- [ ] 3.3 Confirm `:license-evaluation:test` passes, `WorkedExampleTest` and the parity tests included.

## 4. The license plugins and the registry

- [ ] 4.1 Confirm the Gradle license plugin skips or ignores a four-part key without failing; record how here.
- [ ] 4.2 Confirm the Maven plugin's warning on such a key, against a registry copy holding one.
- [ ] 4.3 Describe the four-part key in the license registry's README, with the purl and `cpp://` examples.

## 5. Finalize

- [ ] 5.1 `./gradlew build` and `./gradlew qualityCheck` green.
- [ ] 5.2 Out of scope holds: no override by file name; checksum-only ids get no coordinates (3.1.6).
- [ ] 5.3 No registry key added by this change; the 13 C/C++ overrides wait for 4.1.
