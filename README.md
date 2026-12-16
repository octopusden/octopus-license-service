# octopus-license-service

Generates third-party license files for a component version from JFrog Xray and Artifactory data, checked against a license registry.

For component owners: [the user guide](docs/user-guide/src/license-service-user-guide.adoc) says where the check runs, how to read its result and what to do when it fails.

## Modules

| Module | Directory | Ships as |
| --- | --- | --- |
| `core` | `core/` | Wire DTOs and exceptions, GitHub Packages `org.octopusden.octopus.license:core` |
| `client` | `client/` | Feign client, GitHub Packages `org.octopusden.octopus.license:client` |
| `license-service` | `server/` | Spring Boot service, docker image `ghcr.io/octopusden/license-service` |
| `license-runner` | `runner/` | Command-line runner (`-all` jar) and its TeamCity metarunner, GitHub Packages |
| `license-target-registry` | `engine/target-registry/` | Not published; part of the service. Resolves what a component version releases, from the components registry |
| `license-policy-registry` | `engine/policy-registry/` | Not published; part of the service. Reads the license policy from the license registry and judges a library's licenses |
| `license-inventory` | `engine/inventory/` | Not published; part of the service. Scans what a component version releases: the files, the libraries inside them, their licenses and which are ours, from Artifactory and Xray |
| `license-evaluation` | `engine/evaluation/` | Not published; part of the service. Decides which libraries count and the verdict on each, from the inventory and the license policy; reads no system |
| `license-trust` | `engine/trust/` | Not published; part of the service. Grades how far the library list of a version, and of each released file, can be trusted to be complete; reads no system |
| `license-files` | `engine/files/` | Not published; part of the service. Writes the license files of each released file in the license plugins' format; reads no system |

Which module may depend on which, and how a request flows: [docs/architecture.md](docs/architecture.md).

## API

A generation can take minutes, so the caller starts it, polls it and downloads the result. A finished report is kept in memory for `license-service.report-ttl` (one hour by default), then dropped; once the kept license files pass `license-service.max-stored-bytes` (512 MB), the oldest finished reports go early. At most `license-service.generation-threads` (4) generations run and `license-service.max-queued-reports` (50) wait; past that, a new report is refused. The API needs no authorization.

| Call | Answer |
| --- | --- |
| `POST /rest/api/1/license-reports` with `{"component", "version", "mode"}`; `mode` is `FULL` (default: waits for Xray, produces the license files) or `CHECK` (a quick check on what Xray knows now) | `202` with the report (status `RUNNING`) and its URL in `Location`; while a report for the same component version is still running, that report; `400` for a blank component or version; `404` for a component version the components registry does not know; `503` with `Retry-After` when the queue is full, `503` without it when the components registry is unreachable or the license registry has not been read yet since startup |
| `GET /rest/api/1/license-reports/{id}` | the report: `RUNNING`, `DONE` (with the summary: third-party libraries counted per verdict, and every one not `ALLOWED` with its licenses and files), `EXCLUDED` (with the reason) or `FAILED` (with the error, for example Artifactory or Xray unreachable); `404` for an unknown or expired id |
| `GET /rest/api/1/license-reports/{id}/files` | the license files as one zip; `409` unless the report is `DONE` |

Errors use the envelope `{"error": {"code": 404, "message": "..."}}`. The OpenAPI description is at `/v3/api-docs`, Swagger UI at `/swagger-ui/index.html`.

## Running locally

JDK 25 is needed; the Gradle toolchain downloads one if none is installed.

```bash
./gradlew :license-service:bootRun
```

The `dev` profile switches Spring Cloud Config off, so the service starts with no config server; it reads the systems and their credentials from environment variables, named in `server/src/main/resources/bootstrap-dev.yml`. Then run the runner against it:

```bash
./gradlew :license-runner:shadowJar
java -jar runner/build/libs/license-runner-*-all.jar --url http://localhost:8080 --component my-component --version 1.0.0
```

With `--check-only` it asks for a quick `CHECK` and downloads no license files, for regular builds; RC and RELEASE leave it out. Durations take `45m`, `30s`, `2h` or ISO-8601. It waits out what can pass: a network or gateway error is asked again after a wait that doubles up to a minute, a busy service after the `Retry-After` it gave, and a report the service no longer knows is started again; everything stops at `--timeout`, including a call still under way. The runner writes `license-report.json` and the zip to `--output-dir` (`license-report` by default), prints the summary and exits 0 unless it is asked to fail. Problems are printed with a `WARNING:` prefix.

Four flags fail the build, each off unless given: `--fail-on-not-allowed` (a license the registry does not allow), `--fail-on-unknown` (no known license), `--fail-on-unidentified` (a file nobody could name) and `--fail-on-disagreement` (a library whose license sources would give different verdicts). With any of them on, a release also fails when there is no answer to check: the service is unavailable, the report failed or timed out, no released file could be read, or the arguments could not be read. A `--check-only` run passes then, and never fails on a violation found only in files Xray has not scanned yet. The output is written before the runner exits, and each failing library is printed with an `ERROR:` prefix. A failure is also printed as a TeamCity `buildProblem` message, so the build status says why; the exit code stays non-zero, which is what stops the build's later steps. Publishing the output directory, as TeamCity artifacts for example, is the caller's job.

## Building

```bash
./gradlew build
./gradlew qualityCheck
```
