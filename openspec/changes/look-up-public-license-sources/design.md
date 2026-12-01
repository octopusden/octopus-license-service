## Context

- Builds on `recognise-own-packages`, `recognise-own-files` and `override-any-package`. It needs their ownership rules and their cold Artifactory, and lands after them.
- `JfrogLicenseInventoryScanner` finishes a scan in this order:
  - `ChecksumNamer.name(table)`: layer → internal file name → own module → main `bySha256` → cold `bySha256` → name search;
  - then `LicenseFiller.fill(table)`: Xray's license database for `maven` and `npm` packages without a license.
- `LibraryTable.withoutLicenses()` returns every row without a license, ours included. `Ownership.isOurs(id, facts, foundIn)` is decided only when the table is built.
- `LicenseDatabase` returns nothing for a package it cannot answer, and a failed batch leaves its packages as they were. The new port keeps the same contract.
- Xray gives a checksum-only file as `generic://sha256:{sha256}/{fileName}`: SHA-256 only, with no SHA-1.

### The sources, as the probe used them

| Source | Call | License in the answer |
|---|---|---|
| deps.dev, Go | `GET https://api.deps.dev/v3/systems/go/packages/{module}/versions/v{version}` | `licenses[]`, SPDX |
| deps.dev, hash | `GET https://api.deps.dev/v3/query?hash.type=SHA256&hash.value={base64}` | `results[].version.versionKey` (system, name, version) |
| pub.dev | `GET https://pub.dev/api/packages/{name}/score` | `tags[]`, `license:{spdx-lowercase}` |
| CocoaPods trunk | `GET https://trunk.cocoapods.org/api/v1/pods/{pod}/specs/{version}`, redirected to the podspec on `raw.githubusercontent.com` | `license`, a string or `{type}` |
| GitHub | `GET https://api.github.com/repos/{owner}/{repo}/license` | `license.spdx_id` |

### Worked example: a Grafana-based plugin

- `pkg:golang/github.com/blevesearch/segment@0.9.1`: deps.dev knows `v0.9.1` → `Apache-2.0`, source `PUBLIC_REGISTRY`.
- `pkg:golang/github.com/grafana/grafana/apps/dashboard@(devel)`: there is no version to ask deps.dev, so the repository `grafana/grafana` is asked of GitHub → `AGPL-3.0`, source `PUBLIC_REGISTRY_LATEST`.
- `pkg:golang/github.com/grafana/grafana/pkg/apiserver@(devel)` maps to the same repository, so the answer is reused with no call.
- `pkg:golang/github.com/ex/logview@…`, the plugin's own module, is ours by `internal-names` and is never asked.
- Result: the component no longer has 69 unknown libraries. It has 69 libraries with licenses, of which the Grafana ones are `NOT_ALLOWED`, which is Legal's question.

## Goals / Non-Goals

**Goals:**
- A third-party package with no license from Xray gets one from the public source for its type when that source knows it.
- A checksum-only copy of a public Maven jar gets its Maven name.
- No id of ours and no file content leave the network.
- A report never fails, and never waits long, because a public source is slow or down.

**Non-Goals:**
- Becoming a license database. Answers are kept in memory for a bounded time, never stored.
- Choosing between sources that disagree. A public source is asked only when no other source gave a license, so there is nothing to disagree with.
- Package types with no public source here (`cpp`, `helm`, `huggingfaceml`, generic files by name).

## Decisions

### 1. One port, one adapter per source

- Port `PublicRegistry` in `impl/port`, one scan's view of the registries:
  - `licensesOf(id: PackageId.Purl): Set<String>?`: `null` when no registry names a license, or the one asked failed;
  - `mavenIdBySha256(sha256, fileName): PackageId.Purl?`;
  - `unavailable(): Map<String, Int>`: the sources that failed in this scan, with the lookups each left unanswered;
  - `PublicRegistry.None`, used when disabled, answers nothing and asks nothing.
- Adapters in `impl/adapter/publicregistry/client`: `DepsDevClient`, `PubDevClient`, `CocoaPodsTrunkClient`, `GitHubClient`, over one `PublicHttp` in `impl/adapter/publicregistry`. Each turns one call into licenses or ids, a 404 into `null`, and a failure into `PublicRegistryUnavailableException`.
- `PublicSources` holds the adapters and the cache for the whole service; `forScan()` gives a `RoutingPublicRegistry` per scan.
- `RoutingPublicRegistry` picks the adapter by `PackageId.type`. For `golang` it falls back to GitHub when deps.dev returns `null` and the module starts with `github.com/`. Every other type returns `null` without a call. It catches the adapters' failures (Decision 6), so the port never throws.
- HTTP goes through `java.net.http.HttpClient` and Jackson, both already on the runtime classpath, so no new client library is needed.

### 2. Which id each source is asked with

- `golang`: the module path, as given; the version gets a `v` prefix when it lacks one. A version of `(devel)` or a 64-hex build hash is not a module version, so deps.dev is skipped and the GitHub fallback is asked.
- GitHub repository of a Go module or a Swift package: the second and third path elements after `github.com/`, so `github.com/grafana/grafana/pkg/plugins` maps to `grafana/grafana`.
- `cocoapods`: the root pod, the name before any `/`, with the purl's `#subpath` dropped, at the purl's version.
- `pub`: the name. Every version gets the latest's license.
- pub.dev tags `license:fsf-libre` and `license:osi-approved` are categories, not licenses, and are ignored. The others are upper-cased to their SPDX id (`license:bsd-3-clause` → `BSD-3-Clause`) through a fixed table, and an unknown tag is kept as written.

### 3. Only outside packages are asked

- `LibraryTable.isOurs(id)` exposes the ownership decision for a row with the facts known at that point. The facts are complete once every file is read and `ChecksumNamer` has run.
- `LicenseFiller` asks `PublicRegistry` only for rows without a license that are not ours, after the Xray license database.
- `ChecksumNamer` asks `mavenIdBySha256` only for a file still unnamed and not ours after every earlier step.
- The ownership settings must list our packages of public types before the feature is turned on: see the proposal's rollout note.

### 4. Order of the checksum lookup

- It runs last in `ChecksumNamer`: layer → internal name → own module → main `bySha256` → cold `bySha256` → name search → **deps.dev by SHA-256**.
- It runs after the name search because the name search is what proves a file ours, and a file of ours must not be sent out.
- A hit is kept when its system is `MAVEN`. With several Maven answers, the one whose artifact name and the file name without its extension contain one another wins (`catalina-ha.jar` and `tomcat-catalina-ha`), else the first by name and version. It renames the file exactly as a stored Maven copy does: evidence `CHECKSUM_MATCH`, merged with an existing row of that id.
- The renamed package goes through the existing `LicenseFiller` path: Xray's license database for Maven, then this change's public sources. A non-Maven answer (npm, PyPI) is ignored: its file name is the only id the rest of the pipeline could match.

### 5. Licenses carry their source

- Two sources are added, split by whether the answer is for the version shipped:
  - `PUBLIC_REGISTRY`: deps.dev for a Go module version, CocoaPods trunk for a pod version;
  - `PUBLIC_REGISTRY_LATEST`: pub.dev (latest version only) and GitHub (default branch).
- The port returns `PublicLicenses(names, exactVersion)`; `LicenseFiller` maps it to the source. `LibraryTable.addLicenses(id, licenses, source)` takes the source instead of always writing `LICENSE_DATABASE`.
- Which registry answered is not kept beyond that: the package type tells it.
- Trust: a third-party library whose only source is `PUBLIC_REGISTRY_LATEST` counts toward `LICENSE_NOT_FOR_THIS_VERSION` (`MEDIUM`), with the threshold of `UNKNOWN_LICENSES`. `MEDIUM`, not `LOW`: before this change the same libraries were `UNKNOWN`, which is `MEDIUM` at that threshold, and a license that may be another version's is no worse than none.

### 6. Failures

- A `PublicRegistryUnavailableException` leaves the package as it was. The inventory records `FindingCode.PUBLIC_SOURCE_UNAVAILABLE` (a note, not a violation) once per source per scan, with the number of lookups it left unanswered. No trust rule reads the code: an unanswered package is already unknown or unidentified, which grading counts.
- After the first failure of a source within a scan, that source is not asked again in the same scan, so a source that is down costs one timeout and not one per package.
- When deps.dev fails for a Go module, GitHub is not asked in its place: the module stays as it was, like any unanswered lookup.
- Timeouts: connect 5 s, request 15 s (configurable).

### 7. Cache

- Per scan: `RoutingPublicRegistry` keeps each answer by the key the source is asked with (a Go module version, a GitHub repository, a pod version, a sha256). So all the Grafana modules of one repository cost one GitHub call. `ScanPorts.memoized()` passes it through unchanged.
- Across scans: one process-wide cache of answers and of "not known", expiring after `cache-ttl` (default `PT24H`). Failures are never cached across scans.
- No persistence: a restart asks again.

### 8. Configuration

```yaml
license-service:
  public-sources:
    enabled: false
    timeout: PT15S
    cache-ttl: PT24H
    deps-dev-url: https://api.deps.dev
    pub-dev-url: https://pub.dev
    cocoapods-trunk-url: https://trunk.cocoapods.org
    github-api-url: https://api.github.com
    github-token: # optional, from Vault
```

- The URLs are settings so tests point them at a stub server, and so an Artifactory remote repository or a proxy can stand in later without a code change.
- `enabled: false` wires a `PublicRegistry` that answers `null` to everything, so the scan behaves exactly as today.
- The JVM's standard proxy properties apply to the client. The client follows redirects (CocoaPods trunk redirects to the podspec).

## Out of Scope

- Maven Central's search: SHA-1 only (see the proposal).
- deps.dev for `maven`, `npm` or `pypi` licenses: Xray's license database already answers those. deps.dev answered 2 of the 41 old Maven artifacts.
- Taking a Flutter plugin's iOS pod (`mobile_scanner`, `map_launcher`) from pub.dev under the same name. The plugin's pub package is in the same app and gets its license there.

## Risks / Trade-offs

- **pub.dev and GitHub answer the latest license, not the version's.** A library that changed its license after the version we ship gets the new one. Mitigated: such licenses are kept under `PUBLIC_REGISTRY_LATEST`, and enough of them lower the component's trust to `MEDIUM` (`LICENSE_NOT_FOR_THIS_VERSION`). Where it matters, an override in the registry wins over any source.
- **A public package can share a name with one of ours.** Then it lends ours a license. Mitigated by asking only after ownership and by listing our names in `internal-names`. Not detectable by the service.
- **Several Maven artifacts with one checksum** (a jar republished under a relocated group). The file-name rule picks one; either carries the same license in practice.
- **GitHub's limit without a token** is 60 calls an hour per egress IP, shared by every pod. With a token it is 5000. Without one, the cache keeps a full run of every component near the limit, and beyond it the lookups fail softly (Decision 6).
- **Network dependency on four outside hosts.** A host that is down degrades reports to today's result and does not fail them. The finding makes the gap visible.
