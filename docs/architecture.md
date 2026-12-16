# Architecture

The license service turns a component version into its third-party license files. This page says which module owns what and how a request flows. Class-level detail is left to the code.

## Modules

```mermaid
flowchart TD
    runner --> client
    portal["portal (another repository, later)"] -.-> client
    client --> core
    server --> core
    server --> target
    server --> policy
    server --> inventory
    server --> evaluation
    server --> trust
    server --> notices
    server --> files
    subgraph engine["engine/"]
        target["license-target-registry"]
        policy["license-policy-registry"]
        inventory["license-inventory"]
        evaluation["license-evaluation"]
        trust["license-trust"]
        notices["license-notices"]
        files["license-files"]
    end
    target --> crs["components registry client (published)"]
    policy --> bitbucket["Bitbucket client (published)"]
    inventory --> target
    inventory --> jfrog["Artifactory and Xray clients (published)"]
    evaluation --> inventory
    evaluation --> policy
    trust --> evaluation
    notices --> evaluation
    notices --> artifactory["Artifactory, over the JDK's HTTP client"]
    files --> notices
```

An arrow means "depends on"; a dashed arrow does not exist yet.

`engine/` holds the modules that produce a report: what a version releases, the license policy, the scan that finds each file's licenses, the evaluation that judges them, the grade that says how far the list can be trusted, the copyright notices of the libraries, and the license files. It is a folder, not a module: each part is its own Gradle project, so each reaches only the systems it reads.

| Module | Owns | May depend on | Must never depend on |
| --- | --- | --- | --- |
| `core` | The wire contract: request, report, summary, error envelope, exceptions | nothing | anything |
| `client` | The Feign client for the API | `core` | `server` |
| `runner` | The command line that starts a report, waits for it and writes the files | `client` | `server`, `engine/*` |
| `server` | The Spring Boot service | `core`, `engine/*` | `client`, `runner` |
| `engine/target-registry` (`:license-target-registry`) | What a component version releases, or why it is excluded, from the components registry | the components registry client, `versions-api` | `core`, `server`, Spring, any other system |
| `engine/policy-registry` (`:license-policy-registry`) | The license policy, read from the license registry through Bitbucket (to move to octopus-vcs-facade, [TD-001](tech-debt/001-read-license-registry-through-vcs-facade.md)), and the verdict on one named library | the Bitbucket client, `versions-api` | `core`, `server`, Spring, any other system |
| `engine/inventory` (`:license-inventory`) | The license scan: every file a version releases and every library in it, with the licenses its sources name and whether it is ours; not judged | `license-target-registry` (its model only), the Artifactory and Xray clients | `core`, `server`, Spring, `license-policy-registry` |
| `engine/evaluation` (`:license-evaluation`) | Which libraries of an inventory count (no image layers, OS packages or base-image Python) and the verdict on each | `license-inventory` and `license-policy-registry` (their models only) | `core`, `server`, Spring, any client, any I/O |
| `engine/trust` (`:license-trust`) | Whether the library list of a component version, and of each released file, is complete: its level, reasons and fixes | `license-evaluation` (its model, and through it the inventory's) | `core`, `server`, Spring, any client, any I/O |
| `engine/notices` (`:license-notices`) | The copyright notice of each allowed library whose license asks for one: its holders from its own license files and source headers, its `NOTICE` files, or a label saying why there is none | `license-evaluation` (its model, and through it the inventory's and the policy's), `commons-compress` | `core`, `server`, Spring, `license-files`, any system but Artifactory |
| `engine/files` (`:license-files`) | The license files of each released file that was read: `THIRD-PARTY.txt`, `licenses.xml`, the license texts with their libraries' copyright holders, and `THIRD-PARTY-NOTICES.txt`, in the license plugins' format | `license-evaluation` (its model, and through it the inventory's and the policy's), `license-notices` (its model only) | `core`, `server`, Spring, any client, any I/O, `license-trust` |

Why each rule:

- **`core` depends on nothing**, because every caller imports it: whatever it depends on, every caller pulls in.
- **`client` and `runner` never see `server` or `engine/`.** A caller needs the HTTP contract, not Spring Boot and Tomcat. The runner talks to the service over HTTP like any other caller.
- **`server` never sees `client` or `runner`.** The service does not call itself and knows nothing about who calls it.
- **`engine/` modules never import `core` or Spring.** They work on their own models, richer than the wire; `server` builds them from configuration and maps their results into `core`.
- **Each `engine/` module reads only its own systems.** `license-target-registry` answers "what the registry declares", so it never needs Artifactory or Xray, and the scan builds on its answer instead of asking the registry again.
- **The scan's logic stays apart from its I/O.** Data goes in and a result comes out, so the algorithm is testable without mocks, the way `component-validation` is in octopus-components-registry-service. `license-target-registry` and `license-policy-registry` have that shape: `impl/describer/` and `impl/parser/` with `LicensePolicy` are pure; `impl/RegistryLicenseTargetResolver` and `impl/BitbucketLicensePolicySource` are the only I/O.
- **The license scan needs lookups mid-decision** (a nested archive's build, an SBOM's bytes), so it cannot take all its data up front. Its decisions are pure classes; four orchestrators sequence them through four ports (`BuildRecords`, `ArtifactStore`, `BinaryScanner`, `LicenseDatabase`), tested against in-memory fakes; only `impl/adapter/` sees a client type. Xray sits behind two of the ports, so replacing it changes two adapters.
- **`license-inventory` does not judge.** It names licenses as its sources give them. It does record whether a library is ours: for a file known only by its checksum that takes Artifactory (is a copy in one of our repositories?), which only the scan reads, so `Ownership` answers it there, once. Whether a library counts and whether its license is allowed is evaluation's, with the license policy.
- **`license-evaluation` reads nothing.** Inventory and policy in, assessment out; the judging rule is the policy's (`LicensePolicy.judge`), never a second copy.
- **`license-trust` reads nothing either, and judges no license.** Assessment and registry labels in, grade out. "Is this license allowed" is evaluation's; "is this list complete" is trust's. A grade never decides a build's outcome: the runner does, from the verdicts.
- **`license-notices` reads Artifactory only, and judges no license.** Which libraries to look up is the policy's (`licenses-copyright.txt`, `licenses-notice-file.txt`). Each package is streamed once; the rules that pick the holders are pure classes, and only `impl/adapter/` opens a connection. A failed read is a label (`UNKNOWN`), never a failed report. Answers are kept in memory per library version, since a released version's files never change.
- **`license-files` reads nothing either.** Assessment, policy, the copyright notices found and the downloaded texts in, files out. The texts the registry gives only as a URL are downloaded by the server, which asks the module which URLs it needs first; a text that cannot be downloaded is listed as missing, never a failure.
- **The build outcome is the runner's.** The service only reports. The runner fails a build on a violation, or on sources that disagree, only when its step passes the matching `--fail-on-*` flag; with a flag on, no answer (trust `NONE` included) fails a release and passes a regular build's quick check, whose violations Xray has not scanned yet never fail it. A failure is also a TeamCity build problem, which puts the reason in the build status.

Gradle enforces the dependency rules: a module cannot import what its build file does not declare. This page holds the reasons.

## Request flow

```
TeamCity step (metarunner)
  runner ──client── POST /rest/api/1/license-reports ──► controller → service
                                                           ├─ license policy, as loaded in the background
                                                           │    none loaded yet → 503, nothing stored
                                                           ├─ license target, from the components registry
                                                           │    unknown → 404, unreachable or slower than the deadline → 503 without Retry-After, nothing stored
                                                           │    excluded → store: report EXCLUDED, done
                                                           ├─ store: report RUNNING
                                                           └─ generator, on a background thread, with the target and that policy
                                                                ├─ the license scan (license-inventory)
                                                                │    Artifactory or Xray unreachable → report FAILED
                                                                ├─ evaluation (license-evaluation)
                                                                ├─ trust (license-trust), with the target's labels
                                                                ├─ license texts at a URL, downloaded once and kept
                                                                ├─ copyright notices (license-notices), full report only
                                                                │    a failed read labels that library, the report goes on
                                                                └─ license files (license-files), zipped, then the summary
  runner ──client── GET …/{id} until DONE, EXCLUDED or FAILED
  runner ──client── GET …/{id}/files ──► zip
  runner writes license-report.json and the zip to --output-dir
  runner exits non-zero only when a --fail-on-* flag asks for it and the verdicts fail
```

Only `core` types cross the wire, in both directions.

Errors become `{"error": {"code", "message"}}` in one `@RestControllerAdvice`.

## Inside the server

The server's packages are grouped by role, so a new piece has one obvious place:

```
org.octopusden.octopus.license.service
├── controller/      HTTP only: LicenseReportController, advice/ExceptionInfoHandler
├── service/         the use case: LicenseReportService, LicenseReportGenerator, and their impl/
├── state/           what the server keeps in memory, and the jobs that keep it current
│   ├── report/      LicenseReportStore and ExpiredReportEvictor: reports until their TTL ends
│   └── policy/      LicensePolicyHolder and LicensePolicyRefresher: the current license policy
├── health/          health indicators; they read state and change nothing
└── configuration/   properties and wiring
```

| Package | May use | Never uses |
| --- | --- | --- |
| `controller` | `service.LicenseReportService`; only `core` types in and out | `state`, `engine/`, the generator |
| `service`: the report service | `state.report` (add, finish, find), `state.policy` (`current()`, read once per report), `engine/` `LicenseTargetResolver`, the generator | `controller`, `health` |
| `service`: the generator | only what it is given: the license target and the policy; the scanner, the evaluator, the grader and the copyright notice finder | `state`: a reload or an eviction never changes a running generation |
| `state` | `engine/` models; its own `@Scheduled` job | `service`, `controller`, `health`: state never calls back into the use case |
| `health` | `state`, read-only | anything that writes |
| `configuration` | everything, to wire it | — |

Dependencies point one way: `controller → service → state`, and `health → state`. Nothing hides `state` behind an interface: the store and the holder have one implementation each, and the tests use them as they are.

What each part does on a request:

- the controller only translates HTTP;
- the service checks the request, takes the current license policy, resolves the license target, registers the report and runs the generation in the background; while a report for the same component version is still running, it returns that one instead, so a component version is generated once at a time;
- the generator produces the result from what it was given;
- the report store keeps reports in memory until their TTL ends;
- the policy refresher loads the license policy in the background: every minute until the first load succeeds, then every 15 minutes it checks the registry's head commit and reloads only when it moved; a failed reload keeps the policy it has;
- a pod without a policy stays alive, answers `503` and gets no traffic (see Health and metrics).

## Health and metrics

- **Readiness covers only what this pod holds.** A pod that cannot serve until it has loaded something is unready until it has it: the `licenseRegistry` indicator is down until the license policy is in memory, and up from then on, whatever Bitbucket does later. Liveness stays `livenessState` only: a restart fixes nothing outside the pod.
- **A per-request dependency is never a health indicator.** The components registry, Xray and Artifactory are called per request and shared by every pod. In readiness, an outage would turn every pod unready at once, and block even `GET` of reports already running.
- **Instead, an outage answers `503` with a message, and is counted.** `license.target.resolutions{outcome}` (`license_target_resolutions_total` in Prometheus) counts each resolution as `resolved`, `excluded`, `not_found`, `unavailable` or `error` (an unexpected registry answer); an alert watches `unavailable` and `error`.
- **The scan is counted the same way.** It runs after the report started, so an Artifactory or Xray outage ends the report `FAILED` instead of a `503`. `license.inventory.scans{outcome}` (`license_inventory_scans_total`) counts each scan as `scanned`, `unavailable` or `failed`; an alert watches `unavailable`.
- **A background dependency is counted the same way.** The license policy is refreshed from Bitbucket in the background; once a policy is loaded readiness stays up, so a failing refresh shows only as a metric. `license.policy.refreshes{outcome}` (`license_policy_refreshes_total`) counts each refresh that asks Bitbucket as `loaded`, `unchanged`, `unavailable`, `invalid` or `failed`; an alert watches all but the first two. The gauge `license.policy.problems` (`license_policy_problems`) is the number of registry entries the loaded policy skipped; an alert watches it above 0, since a skipped override still loads.
- **License texts at a URL are counted the same way.** `license.texts.downloads{outcome}` (`license_texts_downloads_total`) counts each text a full report needs as `downloaded`, `cached`, `failed`, `skipped` (a failure remembered for a few minutes) or `shared` (waited for another report's download); a failure only leaves that text out. A quick check writes no files and downloads nothing.
- **Copyright notices are counted the same way.** `license.notices.lookups{outcome}` (`license_notices_lookups_total`) counts each library version a full report looks up as `read`, `cached`, `shared` (waited for another report's read), `failed` or `timed_out` (the report stopped waiting past `license-service.notices.report-budget`, 10 minutes by default); each failed read is logged once with the path it read. A failure only labels that library `UNKNOWN`.
- **Metrics live in `server`.** `engine/` modules know nothing of Micrometer; the server counts what they answer or throw.

## Boundaries

**Narrow at the edges, never in the middle.** `LicenseReportSummary` is built for callers. The scan algorithm works on much more: every released file, checksums, nested archives, build-info, and the reasons behind a trust level.

- **`engine/` has its own model.** It never uses the `core` DTOs. Otherwise every wire change would ripple into the algorithm, and the algorithm would see only what callers are allowed to see.
- **`engine/` reads the external systems; the server maps.** The server passes the license target into the scan, and maps the scan's result into `core` types and the zip.
- **The `LicenseReportGenerator` implementation is that mapping.** `EvaluatingLicenseReportGenerator` scans, evaluates, grades, looks up the copyright notices of a full report and writes the license files; `SummaryMapper` narrows the assessment to third-party counts and violations, maps the grade into `trust` and lists the license texts that could not be written; `LicenseFilesZip` turns the files into the download.

The service stores nothing but the current license policy. Each result records its inputs (license registry commit, generation time, service version), so a difference between two results for one version can be explained later.

