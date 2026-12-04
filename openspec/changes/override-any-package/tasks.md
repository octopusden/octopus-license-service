## 1. Coordinates of any package (Decisions 1, 4)

- [x] 1.1 Write failing unit tests in `LicensePolicyOverrideTest`:
  - [x] 1.1.1 every existing Maven scenario, through `PackageCoordinates` of type `maven`
  - [x] 1.1.2 a `cpp` range override applies to `2.4.71`, not to `3.0`
  - [x] 1.1.3 a `golang` exact override applies to that version only
  - [x] 1.1.4 an empty namespace matches an empty namespace only
  - [x] 1.1.5 same namespace and name, other type: no override
  - [x] 1.1.6 a three-part key never applies to a non-Maven library
  - [x] 1.1.7 a version `versions-api` cannot read matches an exact key and no range
- [x] 1.2 Implement:
  - [x] 1.2.1 `model/PackageCoordinates.kt` — replaces the policy's `MavenCoordinates`
  - [x] 1.2.2 `model/OverrideRule.kt` — `type`, `namespace`, `name`
  - [x] 1.2.3 `model/LicensePolicy.kt` — `judge` and `overrideFor` take `PackageCoordinates`
- [x] 1.3 Confirm `:license-policy-registry:test` passes. Green. The type change was made first as a refactor of its own: `PackageCoordinates.maven(...)` in place of `MavenCoordinates(...)`, every test green, before the non-Maven tests were written.

## 2. Four-part keys (Decision 2)

- [x] 2.1 Write failing unit tests in `LicenseRegistryParserTest`:
  - [x] 2.1.1 `cpp--apache--http_server--[2.4,3)` reads as type `cpp`, namespace `apache`, name `http_server`, a range
  - [x] 2.1.2 `npm----left-pad--1.3.0` reads with an empty namespace
  - [x] 2.1.3 a three-part key reads as type `maven`, as today
  - [x] 2.1.4 two or five parts are problems
  - [x] 2.1.5 an empty type, name or version is a problem
  - [x] 2.1.6 `maven--org.example--sample-lib--1.5` is a problem naming `group--artifact--version`
  - [x] 2.1.7 an unreadable range in a four-part key is a problem
- [x] 2.2 Implement in `impl/parser/OverrideKey.kt`, split from `LicenseRegistryParser`, which passed detekt's function limit. A three-part key with an empty artifact or version is now a problem too, as the spec states for any key. (added on review)
- [x] 2.3 Confirm `:license-policy-registry:test` passes. Green.

## 3. Splitting a library (Decision 3)

- [x] 3.1 Write failing unit tests in `LibraryJudgeTest`:
  - [x] 3.1.1 `pkg:maven/org.example/sample-lib@1.5` → `maven`, `org.example`, `sample-lib`, `1.5`
  - [x] 3.1.2 `pkg:golang/github.com/pkg/browser@v0.0.0-…` → namespace `github.com/pkg`, name `browser`
  - [x] 3.1.3 `pkg:npm/left-pad@1.3.0` → empty namespace
  - [x] 3.1.4 `pkg:npm/left-pad@1.3.0?vcs_url=x` → version `1.3.0`; and a `#` subpath (added on review)
  - [x] 3.1.5 `cpp://apache:http_server:2.4.71` → `cpp`, `apache`, `http_server`, `2.4.71`
  - [x] 3.1.6 `helm://observability-suite` and a checksum-only id → no coordinates
  - [x] 3.1.6b `helm://observability-suite:1.0.280` → empty namespace; `cpp://acme:zlib:compat:1.2.13` → namespace `acme`, name `zlib:compat`. They had no coordinates, so no override applied and nothing warned. (added on review)
  - [x] 3.1.6a `pkg:maven/junit/junit@4.13?type=jar` and `…@4.13#junit` → version `4.13`: the Maven split dropped neither, so an exact key missed. (added on review)
  - [x] 3.1.7 an overridden `cpp` library is `ALLOWED` and overridden; an internal one stays `INTERNAL`
- [x] 3.2 Implement in `evaluation/impl/LibraryJudge.kt`.
- [x] 3.3 Confirm `:license-evaluation:test` passes, `WorkedExampleTest` included. Green; the coordinates are asserted through overrides, as `coordinates()` is private. `parityTest` compiled, not run: it needs the systems named in `PrototypeParityTest`.

## 4. The license plugins and the registry

- [x] 4.1 Confirm the Gradle license plugin skips or ignores a four-part key without failing; record how here. It writes a pom and runs `license-maven-plugin` through `mvn` (`LicenseTask.groovy`), so the key reaches the Maven plugin's reading of 4.2.
- [x] 4.2 Confirm the Maven plugin's warning on such a key. By reading the code, not against a registry copy: `DefaultThirdPartyTool.getProjectFromCustomOverrideFile` logs `id [...] format is invalid, no project found` and returns no project for a key that is not three parts, so the override is skipped and nothing fails.
- [ ] 4.3 Describe the four-part key in the license registry's README, with the purl and `cpp://` examples. A change to the registry repository, with its own review; not done here.

## 5. Finalize

- [x] 5.1 `./gradlew build` and `./gradlew qualityCheck` green.
- [x] 5.2 Out of scope holds: no override by file name; checksum-only ids get no coordinates (3.1.6).
- [x] 5.3 No registry key added by this change; the 13 C/C++ overrides wait for 4.1.
