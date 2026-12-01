## 1. Port and adapters (Decisions 1, 2)

- [ ] 1.1 Write failing unit tests, each adapter against a stub HTTP server:
  - [ ] 1.1.1 `DepsDevClient`: Go `blevesearch/segment` `0.9.1` asks `…/versions/v0.9.1` and returns `Apache-2.0`
  - [ ] 1.1.2 `DepsDevClient`: a version already starting with `v` is not prefixed again
  - [ ] 1.1.3 `DepsDevClient`: 404 returns `null`; 500, 429 and a timeout throw `PublicRegistryUnavailableException`
  - [ ] 1.1.4 `DepsDevClient`: the hash query sends the sha256 as base64 and returns the Maven key; npm-only results return `null`
  - [ ] 1.1.5 `DepsDevClient`: several Maven results, the one whose artifact the file name starts with wins (`catalina-ha.jar` → `tomcat-catalina-ha`), else the first by name and version
  - [ ] 1.1.6 `PubDevClient`: tags `license:bsd-3-clause`, `license:osi-approved` give `BSD-3-Clause`; an unknown tag is kept as written
  - [ ] 1.1.7 `CocoaPodsCdnClient`: the shard path of `Alamofire` is `d/a/9`; license as a string and as `{type}` both read
  - [ ] 1.1.8 `CocoaPodsCdnClient`: `GoogleUtilities@7.13.3#Logger` asks the `GoogleUtilities` podspec
  - [ ] 1.1.9 `GitHubClient`: `license.spdx_id` returned; `NOASSERTION` returns `null`; the token, when set, is sent as a bearer token
  - [ ] 1.1.10 `GitHubClient`: 403 with `x-ratelimit-remaining: 0` throws as unavailable; 403 otherwise returns `null`
  - [ ] 1.1.11 `RoutingPublicRegistry`: a `golang` module that deps.dev does not know falls back to GitHub only under `github.com/`
  - [ ] 1.1.12 `RoutingPublicRegistry`: `(devel)` and a 64-hex version skip deps.dev
  - [ ] 1.1.13 `RoutingPublicRegistry`: `github.com/grafana/grafana/pkg/plugins` maps to the repository `grafana/grafana`
  - [ ] 1.1.14 `RoutingPublicRegistry`: `pypi`, `cpp` and `helm` return `null` without a call
- [ ] 1.2 Implement:
  - [ ] 1.2.1 `impl/port/PublicRegistry.kt`: the port
  - [ ] 1.2.2 `exception/PublicRegistryUnavailableException.kt`
  - [ ] 1.2.3 `impl/adapter/publicregistry/DepsDevClient.kt`, `PubDevClient.kt`, `CocoaPodsCdnClient.kt`, `GitHubClient.kt`
  - [ ] 1.2.4 `impl/adapter/publicregistry/RoutingPublicRegistry.kt`: routing by type and the Go fallback
  - [ ] 1.2.5 `impl/adapter/publicregistry/NoPublicRegistry.kt`: answers `null`, used when disabled
- [ ] 1.3 Confirm `:license-inventory:test` passes.

## 2. Licenses of outside packages (Decisions 3, 5)

- [ ] 2.1 Write failing unit tests:
  - [ ] 2.1.1 `LicenseFillerTest`: a `pub` package without a license gets pub.dev's under `PUBLIC_REGISTRY`
  - [ ] 2.1.2 `LicenseFillerTest`: a Maven package Xray's database answers is not asked of the public registry
  - [ ] 2.1.3 `LicenseFillerTest`: a package of ours by `internal-names` is never asked
  - [ ] 2.1.4 `LicenseFillerTest`: a Go module of ours by rule B (no dot) is never asked
  - [ ] 2.1.5 `LibraryTableTest`: `addLicenses` records the given source; `LICENSE_DATABASE` stays the source for Xray's answers
- [ ] 2.2 Implement:
  - [ ] 2.2.1 `model/LicenseSource.kt`: `PUBLIC_REGISTRY`
  - [ ] 2.2.2 `impl/shared/LibraryTable.kt`: `addLicenses(id, licenses, source)` and `isOurs(id)`
  - [ ] 2.2.3 `impl/completing/LicenseFiller.kt`: asks the public registry after Xray's database, for outside packages only
- [ ] 2.3 Confirm `:license-inventory:test` and `:license-evaluation:test` pass; a new source key must not create a disagreement on its own.

## 3. Names of checksum-only files (Decision 4)

- [ ] 3.1 Write failing unit tests:
  - [ ] 3.1.1 `ChecksumNamerTest`: no stored copy, nothing of ours by name, deps.dev answers a Maven key → renamed with `CHECKSUM_MATCH`
  - [ ] 3.1.2 `ChecksumNamerTest`: the renamed file merges with Xray's row of the same Maven id
  - [ ] 3.1.3 `ChecksumNamerTest`: a file proven ours by the name search is not asked
  - [ ] 3.1.4 `ChecksumNamerTest`: a file renamed from a stored copy is not asked
  - [ ] 3.1.5 `ChecksumNamerTest`: an image layer is not asked
  - [ ] 3.1.6 `ChecksumNamerTest`: deps.dev knowing nothing leaves the file checksum-only
- [ ] 3.2 Implement `impl/completing/ChecksumNamer.kt`: the deps.dev step last, the order of `JfrogLicenseInventoryScanner` unchanged (naming, then filling).
- [ ] 3.3 Confirm `:license-inventory:test` passes.

## 4. Failures and cache (Decisions 6, 7)

- [ ] 4.1 Write failing unit tests:
  - [ ] 4.1.1 the first failure of a source stops further calls to it in the scan; the others keep their licenses as they were
  - [ ] 4.1.2 one `PUBLIC_SOURCE_UNAVAILABLE` finding per source per scan, counting the packages left unasked
  - [ ] 4.1.3 the finding is a note: grading unchanged by it alone
  - [ ] 4.1.4 within a scan, the same id is asked once; two modules of one GitHub repository cost one call
  - [ ] 4.1.5 across scans, an answer and a "not known" are reused until `cache-ttl`, then asked again (clock injected)
  - [ ] 4.1.6 a failure is not reused by the next scan
- [ ] 4.2 Implement:
  - [ ] 4.2.1 `model/FindingCode.kt`: `PUBLIC_SOURCE_UNAVAILABLE(false)`
  - [ ] 4.2.2 `impl/port/ScanPorts.kt`: `publicRegistry`, memoized per scan with the stop-after-failure rule
  - [ ] 4.2.3 `impl/adapter/publicregistry/CachingPublicRegistry.kt`: process-wide, TTL, hits and misses only
- [ ] 4.3 Confirm `:license-inventory:test` and `:license-trust:test` pass.

## 5. Configuration (Decision 8)

- [ ] 5.1 Write failing tests:
  - [ ] 5.1.1 config test: `enabled` unset → the disabled registry; no outside call in a scan
  - [ ] 5.1.2 config test: URLs, timeout, `cache-ttl` and `github-token` bind and reach the adapters
  - [ ] 5.1.3 config test: `enabled: true` with defaults starts with the public URLs
- [ ] 5.2 Implement:
  - [ ] 5.2.1 `configuration/LicenseServiceProperties.kt`: `PublicSourcesProperties`
  - [ ] 5.2.2 `configuration/LicenseServiceConfig.kt`: build the registry and pass it to the scanner
  - [ ] 5.2.3 `JfrogLicenseInventoryScanner` and `JfrogPorts`: take the registry
  - [ ] 5.2.4 `application.yaml`: the settings, commented, `enabled: false`
- [ ] 5.3 Confirm `:license-service:test` passes.

## 6. Rollout prerequisites (proposal, Rollout note)

- [ ] 6.1 From an OKD pod of the service, `curl` each of the four hosts and record the result here.
- [ ] 6.2 Extend `ownership.internal-names` in the config repository: `pub`, `cocoapods` and `golang` names of ours from the run, in Spring Cloud Config, not here. Confirm the list with the owning teams.
- [ ] 6.3 Create a GitHub token without scopes, store it in Vault, and reference it as `github-token`.

## 7. Finalization

- [ ] 7.1 Full build green: `./gradlew build`.
- [ ] 7.2 Static analysis clean (detekt, ktlint as the build runs them).
- [ ] 7.3 Out of scope holds: by grep, no Maven Central search URL, no `cpp`, `helm` or `pypi` adapter, and nothing sent in a body except the deps.dev hash query.
- [ ] 7.4 Rerun the components of the mobile, Grafana-based plugin and Tomcat groups with `service_scan.py --only`, against a service with this change enabled; compare with the saved run:
  - [ ] 7.4.1 unknown `pub`, `cocoapods`, `swift` libraries: expected from 210 down to about 30, all ours or Flutter plugin pods
  - [ ] 7.4.2 the Grafana-based plugin: expected 0 outside Go modules without a license
  - [ ] 7.4.3 unidentified Tomcat jars: expected 0
- [ ] 7.5 Risks in `design.md` still stand as written, or are updated with what the rerun showed.
