## Why

Xray and Artifactory are the only sources the service asks. When neither knows a library, it stays without a license (`UNKNOWN`) or without a name (`UNIDENTIFIED`), and the component's report cannot pass.

In the run over every external component, three groups of third-party libraries fail only for that reason, while a public source answers each of them:

- **Mobile libraries** (Dart, CocoaPods, Swift) in 8 mobile components. Xray's license database has no data for these package types, and the SBOM that lists them carries no license.
- **Grafana's Go modules** in a Grafana-based plugin. They are built from Grafana's source tree at commits Xray has no license for.
- **Renamed copies of public jars**: Tomcat's jars in an application server component and the components built on it, Spring Boot's layer tools, and others. Xray knows them only by checksum, and no Artifactory cache holds a copy, so the service cannot name them.

Measured against the public sources, by the ids and checksums of that run:

| Group | Asked | Answered | Source |
|---|---|---|---|
| Dart packages | 137 | 119 | pub.dev |
| CocoaPods | 64 | 52 | CocoaPods trunk |
| Swift packages | 9 | 6 | GitHub |
| Outside Go modules | 69 | 26, then 42 more | deps.dev, then GitHub |
| Renamed public jars | 72 files | 56 (every Tomcat jar) | deps.dev, by SHA-256 |

The libraries left unanswered are almost all ours, under a name the ownership settings do not list yet. See "Rollout note".

## What Changes

- **Licenses from public sources.** After Xray's license database, every third-party package still without a license is asked of the public source for its type:
  - `golang`: deps.dev at its exact version. When deps.dev does not know that version, GitHub's license for the module's repository, for modules on `github.com`.
  - `pub`: pub.dev, which knows only the latest version.
  - `cocoapods`: the podspec of that version from CocoaPods trunk; a subspec is asked as its root pod.
  - `swift`: GitHub's license for the package's repository, for packages on `github.com`.
- **Names from a public checksum index.** A checksum-only file that Artifactory (main and cold) and the name search have not named or proven ours is looked up by its SHA-256 at deps.dev. A Maven answer renames it the same way a stored Maven copy does, so it merges with Xray's named entry of the same jar. Its license then comes from Xray's license database, as for any Maven package.
- **Only outside ids leave the network.** A package or file already found ours is never asked, and no file content is ever sent.
- **A source that fails never fails a report.** The library stays as it was, and the inventory records a note-level finding naming the source, so a report shows that its lookups were incomplete.
- **Kept apart.** The licenses carry a new source next to `BINARY_SCAN`, `SBOM` and `LICENSE_DATABASE`: `PUBLIC_REGISTRY` when the answer is for the version shipped (deps.dev, CocoaPods), `PUBLIC_REGISTRY_LATEST` when it is for the latest version or the default branch (pub.dev, GitHub).
- **Trust says so.** When enough libraries have licenses only for their latest version, the component gets `LICENSE_NOT_FOR_THIS_VERSION` at `MEDIUM`, the level those libraries had as `UNKNOWN`.
- **Answers are reused.** Within one scan, and across scans for a configured time (hits and misses alike), so that repeated reports of one component do not ask again.
- **Maven Central's search is not used.** It searches by SHA-1 only, and Xray gives the service only a SHA-256 for a checksum-only file. deps.dev indexes Maven Central jars by SHA-256.

## Affected areas

- `engine/inventory`:
  - a new port for public sources, with one adapter per source;
  - `LicenseFiller` asks it after Xray, for outside packages only;
  - `ChecksumNamer` asks it last;
  - two new `LicenseSource` values and a new `FindingCode`.
- `engine/trust`: a new reason code, `LICENSE_NOT_FOR_THIS_VERSION`.
- `server`: configuration under `license-service.public-sources`, wired into the scanner.
- Behavior change for consumers:
  - mobile, Go and Swift libraries that were `UNKNOWN` get a license and a verdict. For the Grafana modules that verdict is `NOT_ALLOWED` (AGPL-3.0) rather than `UNKNOWN`;
  - renamed public jars leave `UNIDENTIFIED`;
  - `licensesBySource` may hold the new keys `PUBLIC_REGISTRY` and `PUBLIC_REGISTRY_LATEST`, reports may carry the new finding code, and trust may carry the new reason.
- Network: the service's pods call `api.deps.dev`, `pub.dev`, `trunk.cocoapods.org` and `api.github.com` over HTTPS. CocoaPods trunk redirects to the podspec on `raw.githubusercontent.com`, so that host must be reachable too.

## Out of scope

- **Old Maven artifacts without a license in their POM.** deps.dev knows 2 of the 41; overrides in the registry fix them.
- **C/C++ libraries named by an SBOM.** No public source keys them by Xray's `cpp://` id; overrides fix them.
- **Files nobody published.** Jars rebuilt by Red Hat's rpm (`atinject`, `aopalliance`, `google-guice`, `commons-lang3`), `gradle-wrapper.jar`, and agents repackaged in images: no index holds their checksums. These are left for later.
- **SBOMs that carry licenses.** That is a change in each mobile build's generator, not here.
- **Version-exact licenses for pub and GitHub.** Neither source answers per version; see the design's risks.

## Rollout note

- **Off by default.** `license-service.public-sources.enabled` is `false` until the pods' egress to the five hosts is confirmed.
- **Ownership settings first.** Before turning it on, extend `ownership.internal-names` with our own packages that the run found under public package types. Otherwise their names are sent to pub.dev and CocoaPods, and a public package of the same name could lend them its license:
  - `pub`: our Flutter packages that are not on pub.dev (the run found 15);
  - `cocoapods`: the iOS pods of those packages (6 in the run);
  - `golang`: a plugin module named after a GitHub path it does not live at.
- **A GitHub token** (read-only, no scopes) raises GitHub's limit from 60 to 5000 calls an hour. Without one, the Swift and Go lookups through GitHub stop once the limit is reached; with the cache, the run over every component needs about 60 distinct repositories.
