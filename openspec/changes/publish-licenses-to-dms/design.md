## Context

- The service's zip (`LicenseFilesZip`) holds `NOT-CHECKED.txt` and one folder per released file that was read (`FolderPlanner`). The runner saves it as `<component>-<version>-licenses.zip` and the report as `license-report.json` (`LicenseRunnerCommand.write`).
- A released file's `entry` is `group:artifact:extension[:classifier]` for Maven and `image:tag` for an image. `DECLARED` files come from the registry's `GAV` and `docker` fields, the same fields the release templates publish to DMS as the distribution (`DISTRIBUTION_ARTIFACTS_COORDINATES` and its docker variant).
- DMS (`maven-dms-plugin:upload-artifacts`):
  - a `file:///path?artifactId=A&classifier=C` upload gets the GAV `<prefix>.<component>.<type>:A:<version>:<ext>:C`;
  - only `artifactId` and `classifier` can be set, each `[a-zA-Z0-9_,-]+`;
  - a missing file fails the step; empty coordinates are a warning;
  - after publishing, a type other than `notes`, `report`, `manuals` fails, unless the same GAV comes again with the same sha256;
  - before publishing, an upload overwrites (`failOnAlreadyExists` is false by default).
- `ACCESS_COMPLIANCE_ARTIFACTS` belongs to `ROLE_DMS_USER`, a default role of the F1 realm, and to `ROLE_ADMIN`.
- Both release templates run every step only if all previous steps succeeded. No step there is soft.

## Worked example

Component `acme`, version `2.4.0`. The registry declares `com.example.acme:acme-server:zip`, `com.example.acme:acme-server:tar.gz:linux` and image `octopusden/acme-api`. A Maven pattern also selects `com.example.acme:acme-tools:jar`.

The summary's `releasedFiles`:

| entry | kind | declared | folder |
|---|---|---|---|
| `com.example.acme:acme-server:zip` | MAVEN | true | `acme-server-2.4.0.zip` |
| `com.example.acme:acme-server:tar.gz:linux` | MAVEN | true | `acme-server-2.4.0-linux.tar.gz` |
| `octopusden/acme-api:2.4.0` | DOCKER | true | `octopusden_acme-api_2.4.0` |
| `com.example.acme:acme-tools:jar` | MAVEN | false | `acme-tools-2.4.0.jar` |

The runner writes:

```
license-report/
  license-report.json
  license-report.html
  acme-2.4.0-licenses.zip
    license-report.html
    acme-server-2.4.0-licenses-zip.zip
    acme-server-2.4.0-licenses-tar_gz-linux.zip
    acme-api-2.4.0-licenses-docker.zip
    other/acme-tools-2.4.0.jar.zip
  dms/
    acme-server-2.4.0-licenses-zip.zip
    acme-server-2.4.0-licenses-tar_gz-linux.zip
    acme-api-2.4.0-licenses-docker.zip
```

The runner prints, with `<dms>` the absolute `file:` URI of `license-report/dms/`:

```
##teamcity[setParameter name='DMS_LICENSES_ARTIFACTS_COORDINATES' value='<dms>/acme-server-2.4.0-licenses-zip.zip?artifactId=acme-server&classifier=licenses-zip,<dms>/acme-server-2.4.0-licenses-tar_gz-linux.zip?artifactId=acme-server&classifier=licenses-tar_gz-linux,<dms>/acme-api-2.4.0-licenses-docker.zip?artifactId=acme-api&classifier=licenses-docker']
```

`acme-tools` has no DMS name and no coordinate: the registry does not declare it, so DMS has no distribution artifact to attach it to. Its zip keeps the folder name.

## Goals / Non-Goals

**Goals:**
- Each distribution artifact in DMS has a license zip the Delivery Portal finds by a fixed rule.
- A person can read a release's license state without opening JSON.
- No license outcome or service state fails a release through the upload step; only a failed upload does.

**Non-Goals:**
- Deciding whether a release fails on a violation: that stays with the runner's `--fail-on-*` flags.
- A new DMS artifact type. The one DMS change, `skipIfPublished` on `upload-artifacts`, is its own change in octopus-dms-service.

## Decisions

### 1. The runner repackages; the service's zip stays

- The service keeps one zip with folders. The runner builds the inner zips, the HTML and `dms/`.
- Why: the download endpoint is the API contract, and the portal will read it through `client`. Packaging for DMS is a release concern, which the runner owns.
- The runner still depends on `client` only.

### 2. The summary says which folder is which file

- `LicenseReportSummary.releasedFiles: List<ReleasedFileSummary>`; `ReleasedFileSummary(entry, kind, declared, folder)`.
- `kind` is a string (`MAVEN`, `DOCKER`, `FILE_SHARE`), like `TrustReason.code`: a newer service can add a kind an older runner still reads.
- Lists every selected file, in listing order; `folder` is null for a file with no folder and for every file of a CHECK report.
- Why in the summary and not a file in the zip: a CHECK caller and the portal want it without downloading the zip.

### 3. Only declared Maven files and images get a DMS license zip

- Declared = the registry's `GAV` and `docker` fields, which is what the release templates publish as the distribution.
- `PATTERN` and `DOCKER_BUILD` files keep their inner zip in the build's zip, with no DMS coordinate.
- `FILE_SHARE` entries have no artifactId to match on, so no DMS coordinate either.

### 4. The naming rule

- Maven `g:a:ext[:c]`: artifactId `a`, classifier `licenses-<ext>` plus `-<c>` when there is one.
- Image `path/name[:tag]`: artifactId `name`, the last path segment, classifier `licenses-docker`. `octopusden/app/app-server:1.2` gives `app-server`.
- Every character outside `[A-Za-z0-9_-]` becomes `_`, in artifactId and classifier alike.
- The extension is in the classifier because one artifactId often ships as both `zip` and `tar.gz`.
- `licenses` leads the classifier, so the portal can tell a license zip from any other compliance artifact by prefix.
- Only declared files are named, because the portal works the names out from the declared distribution. A file that is read but not declared, such as a pattern match or another tag of a declared image, never changes a declared file's name.
- Two declared Maven or image files in one report that map to the same pair: each gets `-<group>` added to its classifier, the groupId for Maven and the image path before the name for an image, with `.` and `/` as `_`. `com.a:app:zip` and `com.b:app:zip` give `licenses-zip-com_a` and `licenses-zip-com_b`.
  - The portal matches the plain classifier first, then the one with the distribution's group. Both are derived from the distribution artifact alone.
  - Rejected: a counter suffix, which the portal could not reproduce. Rejected: the group in every classifier, which makes every name long for a case no component has today.
  - Names that are still equal with the group added (groups that differ only in characters DMS does not allow, or a group suffix that equals another file's classifier) get no name. So do names whose DMS file names, `<artifactId>-<version>-<classifier>.zip`, are equal, since the outer zip cannot hold two entries with one name. Those files stay out of DMS with a warning, and the release goes on. A file whose name is another file's plain name gets no name either, because the portal tries the plain name first and would find it for that other file.
  - A built image stands for a declared image only when the tags agree, if the declared image has one (`CandidateSelector`). So another tag's licenses are never published for the declared image. In the 2026-12-14 run all 44 declared images in explicit external components had the built tag.
- The file name in `dms/` and in the outer zip is `<artifactId>-<version>-<classifier>.zip`, the name DMS gives the file. A file with no DMS name (undeclared, `FILE_SHARE`, or an unresolved clash) is `other/<folder>.zip`. The service's folder names are unique, but one could equal a DMS file name at the top level; the subfolder rules that out.
- Lives in `DmsLicenseNaming`, a pure object, tested against the table in the proposal.

### 5. Inner zips are reproducible

- Every entry gets the same fixed time; entries keep the service's order; no extra fields.
- Why: a checklist and a release, or two release runs before publishing, upload the same bytes when nothing changed, so DMS keeps one stable sha256 per license zip.
- The HTML holds the generation time, so it is never in an inner zip.

### 6. The HTML is rendered by the runner from the JSON and `licenses.xml`

- `LicenseReportHtml.render(report, libraries)`: pure, escapes every value, inline CSS, no script.
- `libraries` comes from `LicensesXmlReader`, which reads each folder's `licenses.xml` into `(groupId, artifactId, version, licenses)`.
- No verdict per library in the per-file tables: `licenses.xml` has none, and joining it to `violations` by name would guess. Violations get their own section, with their files.
- An excluded or failed report renders a short page with the reason or the error. A CHECK report renders the summary sections only.
- Rejected: rendering in the service. `license-files` may not depend on trust, and the service would then own a presentation format two callers read differently.

### 7. `dms/` is written loose, and the outer zip is not uploaded

- `UploadArtifactsToDMS` uploads files, never unpacks, so the declared license zips are written loose in `dms/`.
- No `dms/` directory when the report is not DONE in FULL mode, or when no declared file has a folder.
- `removePreviousOutput` also removes `dms/` and `license-report.html`, so a reused directory never publishes an earlier run.

### 8. The runner hands DMS coordinates to the build; DMS's own metarunner uploads

- After writing `dms/`, the runner prints `##teamcity[setParameter name='DMS_LICENSES_ARTIFACTS_COORDINATES' value='…']`.
  - Each coordinate is `<file URI>?artifactId=<a>&classifier=<c>`, comma separated: the `file:` form `upload-artifacts` parses with `URI.create`.
  - The URI comes from `Path.toUri()`, so spaces and Windows drive letters are encoded the way the plugin expects.
  - A comma in the path is written as `%2C`: the plugin splits the parameter on commas before it parses each URI, and `Path.toUri()` leaves commas as they are.
  - The value is escaped for TeamCity (`|`, `'`, `[`, `]`, line breaks) by `TeamCityMessage`.
- Nothing to publish prints nothing. The template's empty default stays, and `upload-artifacts` with no coordinates does nothing and passes.
- The templates upload with `UploadArtifactsToDMS`, `ARTIFACT_TYPE=compliance-artifacts`. It reads each file from the agent's disk and sends it to DMS, which stores it; nothing goes to Artifactory first.
  - The plugin builds every target before it uploads anything, so a missing file fails the step with nothing uploaded.
  - A failed upload fails the step.
- A published version is skipped by `skipIfPublished=true` on the upload step (`SKIP_IF_PUBLISHED` on the metarunner, a separate change in octopus-dms-service). A published version is the delivered record; a correction goes through unpublish, rerun, publish.
  - `failOnAlreadyExists` can't do it: `false` still fails on a published version with changed zips, and `true` fails the release's re-upload of what the checklist uploaded.
- Only `compliance-artifacts` go to DMS. The HTML is not uploaded: as a `report` it would stay replaceable after publishing while the zips are not, so the two could stop matching.
- Rejected: our own publish metarunner reading a manifest with a shell loop. It duplicated what `UploadArtifactsToDMS` does.

## TeamCity template proposal (applied by hand)

Both templates already inherit `env.LICENSE_SERVICE_URL`. Neither defines `env.LICENSE_RUNNER_JAVA_HOME`; set it on the templates' project to `%env.JDK_25_0_x64%` (or the agent's JDK 25 variable).

On both templates, add the parameter `DMS_LICENSES_ARTIFACTS_COORDINATES` with an empty value, so the upload step's reference resolves when the runner sets nothing.

**`CdReleaeChecklistValidation`**, after `Upload_CRN_HTML_to_DMS`:

1. `Generate_License_Files`, metarunner `Generate License Files`
   - `COMPONENT_NAME=%COMPONENT_NAME%`, `BUILD_VERSION=%BUILD_VERSION%`, `LICENSE_OUTPUT_DIR=license-report`, `LICENSE_RUNNER_ARGS=--fail-on-not-allowed`
   - condition: `RELENG_SKIP=false`, `DISTRIBUTION_EXPLICIT=true`, `DISTRIBUTION_EXTERNAL=true`
2. `Upload_License_Files_to_DMS`, metarunner `UploadArtifactsToDMS` (octopus-dms-service)
   - `COMPONENT_NAME=%COMPONENT_NAME%`, `BUILD_VERSION=%BUILD_VERSION%`, `ARTIFACT_TYPE=compliance-artifacts`, `ARTIFACTS_COORDINATES=%DMS_LICENSES_ARTIFACTS_COORDINATES%`, `DMS_PUBLISH_VALIDATION_LOG_FILE=%DMS_PUBLISH_VALIDATION_LOG_FILE%`, `SKIP_IF_PUBLISHED=true` once the DMS client that has it is released (expected 2.1.6). That means raising `DMS_CLIENT_VERSION`, which every DMS step in the template shares
   - condition: as step 1, plus `DISTRIBUTION_DEPLOY_DISABLED=false`
3. Add `license-report => license-report` to `ARTIFACT_PATH`.

The version is not published yet at the checklist, so this upload overwrites any earlier one.

**`CDRelease`**, after `Upload_doc_to_DMS` / `RUNNER_1657` and before `Publish_Status_in_DMS`:

1. `Generate_License_Files`, as above.
2. `Upload_License_Files_to_DMS`, as above.
3. The same `ARTIFACT_PATH` line.

Before `Publish_Status_in_DMS`, the release's upload replaces the checklist's. After it, a rerun (for example to update the release notes) uploads nothing and keeps the license files of the first release (Decision 8).

## Out of Scope

- DEB and RPM: no license files exist for them (see proposal).
- Uploading the outer zip to DMS: it repeats the inner zips and holds non-distribution files.

## Risks / Trade-offs

- **The portal must follow the naming rule.** It is a convention, not a link DMS stores. Mitigation: one rule, in the spec, with the proposal's table as its test.
- **A change in the registry's GAV between checklist and release** leaves the checklist's license zip in DMS under the old name. It is not published yet, so a release manager can delete it; the release uploads the right one.
- **A rerun after publishing keeps the first release's license files**, even when Xray or the registry has changed since. Accepted: a published version is the delivered record; a correction goes through unpublish, rerun, publish.
- **The published skip needs a DMS client release.** Until the templates run a `DMS_CLIENT_VERSION` with `skipIfPublished`, a rerun of a published release passes when the license zips are unchanged (Decision 5) and fails when they changed.
- **Not every declared file gets a license zip.** In the 2026-12-14 run, 260 of 275 declared files of explicit external components had one. The rest:
  - 12 are old releases whose file is no longer in Artifactory. A release validates its distribution first, so a new release has the file.
  - 1 is a `file:///` share path (`FILE_SHARE`), with no artifactId to match.
  - 1 is a config `yaml` with no libraries, so the service makes no folder for it.
  - 1 is a plain `zip` that the service resolved to a file of another classifier. That is a service bug, separate from this change.
- **Same agent, same build:** the coordinates are paths on the agent that ran the runner, so the upload step must follow it in the same build. Both templates run their steps in one build on one agent.
