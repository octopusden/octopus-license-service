## 1. Port and adapters (Decisions 1, 2)

- [x] 1.1 Write unit tests, each adapter against a stub HTTP server (`StubRegistries`). Answers are shaped as the real registries gave them on 2026-12-01:
  - [x] 1.1.1 `DepsDevClient`: Go `blevesearch/segment` `0.9.1` asks `…/versions/v0.9.1` and returns `Apache-2.0`
  - [x] 1.1.2 `RoutingPublicRegistry`: a version already starting with `v` is not prefixed again
  - [x] 1.1.3 `DepsDevClient`: 404 and an empty license list return `null`; 500, 429 and a timeout throw `PublicRegistryUnavailableException`
  - [x] 1.1.4 `DepsDevClient`: the hash query sends the sha256 as base64; npm results are dropped, Maven kept
  - [x] 1.1.5 `RoutingPublicRegistry`: among several Maven results, the one whose artifact name and the file name without its extension contain one another wins (`catalina-ha.jar` → `tomcat-catalina-ha`), else the first by name and version
  - [x] 1.1.6 `PubDevClient`: `license:bsd-3-clause` gives `BSD-3-Clause`; `fsf-libre`, `osi-approved` and `unknown` are not licenses; an unlisted tag is kept as written
    - `license:unknown` added after the probe: pub.dev gave it for 3 of the run's packages.
  - [x] 1.1.7 `CocoaPodsTrunkClient`: `…/api/v1/pods/{pod}/specs/{version}`; license as a string and as `{type}` both read; an unknown version is 404
    - First written against the CDN, whose path is sharded by the MD5 of the pod name. Sonar flagged the MD5 (S4790). Trunk answers by name and version, so no hash is needed, and the CDN's two redirect hosts drop out. (added on review)
  - [x] 1.1.8 `RoutingPublicRegistry`: `GoogleUtilities@7.13.3#Logger` and `#Network` ask the `GoogleUtilities` podspec once
  - [x] 1.1.9 `GitHubClient`: `license.spdx_id` returned; `NOASSERTION` returns `null`; the token is sent as a bearer token, and no header without one
  - [x] 1.1.10 `GitHubClient`: 403 with `x-ratelimit-remaining: 0` throws as unavailable; 403 otherwise returns `null`
  - [x] 1.1.11 `RoutingPublicRegistry`: a `golang` module that deps.dev does not know falls back to GitHub, only under `github.com/`
  - [x] 1.1.12 `RoutingPublicRegistry`: `(devel)` and a 64-hex version skip deps.dev
  - [x] 1.1.13 `RoutingPublicRegistry`: `github.com/grafana/grafana/apps/dashboard` and `github.com/grafana/grafana` both map to `grafana/grafana`, asked once
  - [x] 1.1.14 `RoutingPublicRegistry`: `pypi`, `maven` and `npm` return `null` without a call
  - [x] 1.1.15 `RoutingPublicRegistry`: deps.dev failing for a Go module does not fall back to GitHub (added on review)
- [x] 1.2 Implement:
  - [x] 1.2.1 `impl/port/PublicRegistry.kt`: the port, with `unavailable()` and `None`
  - [x] 1.2.2 `exception/PublicRegistryUnavailableException.kt`
  - [x] 1.2.3 `impl/adapter/publicregistry/PublicHttp.kt`; `impl/adapter/publicregistry/client/`: `DepsDevClient.kt`, `PubDevClient.kt`, `CocoaPodsTrunkClient.kt`, `GitHubClient.kt`
  - [x] 1.2.4 `impl/adapter/publicregistry/RoutingPublicRegistry.kt`: routing by type, the Go fallback, the choice among Maven answers
  - [x] 1.2.5 `PublicRegistry.None` instead of a `NoPublicRegistry` class: an object on the port is enough
  - [x] 1.2.6 `impl/adapter/publicregistry/PublicSources.kt`: the adapters and cache for the service, `forScan()` per scan (added on review)
- [x] 1.3 Confirm `:license-inventory:test` passes. Green: `PublicRegistryAdaptersTest` 10, `RoutingPublicRegistryTest` 14.

## 2. Licenses of outside packages (Decisions 3, 5)

- [x] 2.1 Write unit tests:
  - [x] 2.1.1 `LicenseFillerTest`: a `pub` package without a license gets the registry's, under `PUBLIC_REGISTRY`; the Maven one keeps `LICENSE_DATABASE`
  - [x] 2.1.2 `LicenseFillerTest`: a package Xray's database answers is not asked of the public registry
  - [x] 2.1.3 `LicenseFillerTest`: a package of ours by `internal-names` is never asked
  - [x] 2.1.4 `LicenseFillerTest`: a Go module of ours by rule B (no dot) is never asked
  - [x] 2.1.5 `LibraryTableTest`: the existing calls pass `LICENSE_DATABASE` explicitly; `addLicenses` records the given source
  - [x] 2.1.6 `LicenseFillerTest`: a package with a license from any source is not asked (added on review)
- [x] 2.2 Implement:
  - [x] 2.2.1 `model/LicenseSource.kt`: `PUBLIC_REGISTRY`
  - [x] 2.2.2 `impl/shared/LibraryTable.kt`: `addLicenses(id, licenses, source)` and `isOurs(id)`
  - [x] 2.2.3 `impl/completing/LicenseFiller.kt`: asks the public registry after Xray's database, for outside packages only
- [x] 2.3 Confirm `:license-inventory:test` and `:license-evaluation:test` pass. Green. A library with only `PUBLIC_REGISTRY` names has one source, so it cannot disagree.

## 3. Names of checksum-only files (Decision 4)

- [x] 3.1 Write unit tests:
  - [x] 3.1.1 `ChecksumNamerTest`: no stored copy, nothing of ours by name, the index answers a Maven id → renamed with `CHECKSUM_MATCH`
  - [x] 3.1.2 `ChecksumNamerTest`: the renamed file merges with Xray's row of the same Maven id and keeps its licenses
  - [x] 3.1.3 `ChecksumNamerTest`: a file proven ours by the name search is not asked
  - [x] 3.1.4 `ChecksumNamerTest`: a file renamed from a stored copy is not asked
  - [x] 3.1.5 `ChecksumNamerTest`: an image layer is not asked
  - [x] 3.1.6 `ChecksumNamerTest`: the index knowing nothing leaves the file checksum-only with its licenses
  - [x] 3.1.7 `ChecksumNamerTest`: an `.apk`, ours by its kind, is not asked (added on review)
    - Found while writing 3.1: the namer's own checks (internal name, own module, stored copies, name search) do not cover the `.apk` and `classes.jar` rules. The step asks `table.isOurs` first, so every ownership rule applies.
- [x] 3.2 Implement `impl/completing/ChecksumNamer.kt`: the index last, after `table.isOurs`; the scanner's order (naming, then filling) unchanged.
- [x] 3.3 Confirm `:license-inventory:test` passes. Green: `ChecksumNamerTest` 28.

## 4. Failures and cache (Decisions 6, 7)

- [x] 4.1 Write unit tests (`RoutingPublicRegistryTest`, `JfrogLicenseInventoryScannerTest`):
  - [x] 4.1.1 the first failure of a source stops further calls to it in the scan; other sources still answer
  - [x] 4.1.2 one `PUBLIC_SOURCE_UNAVAILABLE` finding per source, after the file findings, with the lookups left unanswered
  - [x] 4.1.3 the finding is a note: `PUBLIC_SOURCE_UNAVAILABLE(false)`, and no trust rule maps it
  - [x] 4.1.4 within a scan the same key is asked once; two modules of one GitHub repository cost one call
  - [x] 4.1.5 across scans an answer and a "not known" are reused until `cache-ttl`, then asked again (clock injected)
  - [x] 4.1.6 a failure is not reused by the next scan
- [x] 4.2 Implement:
  - [x] 4.2.1 `model/FindingCode.kt`: `PUBLIC_SOURCE_UNAVAILABLE(false)`
  - [x] 4.2.2 `impl/port/ScanPorts.kt`: `publicRegistry`, passed through `memoized()`; the per-scan memo and the stop-after-failure rule live in `RoutingPublicRegistry`, which is already per scan
  - [x] 4.2.3 `impl/adapter/publicregistry/AnswerCache.kt`: shared, TTL, answers and "not known" only, expired entries purged past 50 000
  - [x] 4.2.4 `JfrogLicenseInventoryScanner`: the findings from `unavailable()`
- [x] 4.3 Confirm `:license-inventory:test` and `:license-trust:test` pass. Green.

## 5. Configuration (Decision 8)

- [x] 5.1 Write tests (`LicenseServiceConfigTest`):
  - [x] 5.1.1 `enabled` unset → `access()` is `null`, the scanner gets no public sources
  - [x] 5.1.2 URLs, timeout, `cache-ttl` and `github-token` bind
  - [x] 5.1.3 `enabled: true` with defaults gives the public URLs, 15 s, 24 h, no token, and the scanner starts
- [x] 5.2 Implement:
  - [x] 5.2.1 `configuration/LicenseServiceProperties.kt`: `PublicSourcesProperties` and `access()`
  - [x] 5.2.2 `configuration/LicenseServiceConfig.kt`: pass `access()` to the scanner
  - [x] 5.2.3 `JfrogLicenseInventoryScanner` and `JfrogPorts`: take `PublicSourcesAccess`
  - [x] 5.2.4 `application.yaml`: the settings, commented, `enabled: false`
  - [x] 5.2.5 `model/PublicSourcesAccess.kt`, as `ArtifactoryAccess` is for the cold Artifactory (added on review)
- [x] 5.3 Confirm `:license-service:test` passes. Green: 132.

## 6. Rollout prerequisites (proposal, Rollout note)

- [x] 6.1 From an OKD pod of the service, ask each of the five hosts (`api.deps.dev`, `pub.dev`, `trunk.cocoapods.org`, `raw.githubusercontent.com`, `api.github.com`) and record the result here.
  - 2026-12-01: all five answered from the pod, directly, with no proxy. The pod has no `curl`, so each request went through `openssl s_client`, the same GET the service sends. Results: the deps.dev Go version and SHA-256 query, pub.dev's score, trunk's 302 to `raw.githubusercontent.com` and the podspec there, and GitHub's repository license all gave the expected answer.
  - CocoaPods trunk redirects to `raw.githubusercontent.com`; found while writing 1.1.7. (added on review)
- [ ] 6.2 Deferred: `public-sources.enabled: true` goes into the config first, without these names. Until they land, our own `pub` and `cocoapods` packages are sent to pub.dev and CocoaPods by name. Extend `ownership.internal-names` in the config repository with the `pub` and `cocoapods` names of ours from the run (the `golang` one is already there), in Spring Cloud Config, not here. Confirm the list with the owning teams.
- [ ] 6.3 Create a GitHub token without scopes, store it in Vault, and reference it as `github-token`.

## 7. Licenses only for the latest version (review)

- [x] 7.1 Write unit tests:
  - `RoutingPublicRegistryTest`: deps.dev and CocoaPods answers are for the exact version; pub.dev, GitHub and the Go fallback to GitHub are not
  - `LicenseFillerTest`: the first under `PUBLIC_REGISTRY`, the others under `PUBLIC_REGISTRY_LATEST`
  - `IdentificationRuleTest`, `FileGraderTest`: 5 of 50 libraries licensed only by `PUBLIC_REGISTRY_LATEST` give `LICENSE_NOT_FOR_THIS_VERSION`; one confirmed by another source is not counted; 4 is below the threshold
  - `TrustReasonCodeTest`: the new code is `MEDIUM`
- [x] 7.2 Implement: `PublicLicenses` returned by the port, `LicenseSource.PUBLIC_REGISTRY_LATEST`, `TrustReasonCode.LICENSE_NOT_FOR_THIS_VERSION`, counted by `IdentificationRule` and `FileGrader` with `IdentificationShare.tooManyLatestOnly`.
- [x] 7.3 Confirm `./gradlew build qualityCheck` passes. Green: 944 tests.

## 8. Finalization

- [x] 8.1 Full build green: `./gradlew build`, 596 tests, none skipped.
- [x] 8.2 Static analysis clean: detekt and ktlint as the build runs them. Fixed on the way: `ThrowsCount` in `PublicHttp` (the send moved to its own function), line lengths, class ordering, ktlint formatting.
- [x] 8.3 Out of scope holds, by grep over `engine/inventory/src/main`: no `search.maven.org`, no adapter for `cpp`, `helm` or `pypi`, and every call is a GET (`PublicHttp` builds `GET()` only).
- [ ] 8.4 Rerun the components of the mobile, Grafana-based plugin and Tomcat groups with `service_scan.py --only`, against a service with this change enabled; compare with the saved run:
  - [ ] 8.4.1 unknown `pub`, `cocoapods`, `swift` libraries: expected from 210 down to about 33, all ours, Flutter plugin pods, or a license the source does not name
  - [ ] 8.4.2 the Grafana-based plugin: expected 0 outside Go modules without a license
  - [ ] 8.4.3 unidentified Tomcat jars: expected 0
- [x] 8.5 Risks in `design.md` still stand; the one on latest-version licenses is now mitigated by `LICENSE_NOT_FOR_THIS_VERSION` (section 7). The probe's GitHub limit was reached at about 60 calls, which confirms the risk on GitHub's limit.
