## Why

The release templates should publish each distribution artifact's license files to DMS, under a name the Delivery Portal can match, with a readable report next to them. A release with nothing to publish passes with a warning; a failed upload fails it. Today none of that is possible.

An RC or a release gets its license files as one zip, `<component>-<version>-licenses.zip`, with a folder per released file. Nothing in it can go to DMS as it is:

- DMS registers files, not folders, so a folder cannot become a distribution's license artifact.
- Nothing ties a folder to the distribution artifact it describes. The Delivery Portal could not pick a distribution's licenses on its own.
- The only readable output is `license-report.json`. Release managers read JSON to learn whether a release is clean.

The release templates do not run the license runner, and publish nothing to DMS. A DMS upload step that fails also fails the release, so a careless publishing step could stop production releases over a side output.

## What Changes

**Part A: the summary names each released file and its folder**

- `core`: the summary gains `releasedFiles`. Each entry gives the file's `entry`, `kind`, whether the components registry declares it, and the name of its folder in the zip (none when the file has no folder).
- The change is additive. The service's zip and its download endpoint do not change.

**Part B: the runner's package**

- The runner repackages the service's zip. `<component>-<version>-licenses.zip` now holds:
  - `license-report.html`;
  - `NOT-CHECKED.txt`, when the service wrote one;
  - one zip per released file that has a folder, its files at the root. A Maven file or image is named `<artifactId>-<version>-<classifier>.zip` after its DMS name (`acme-server-2.4.0-licenses-zip.zip`); any other file is `other/<folder>.zip`.
- The inner zips are byte-identical for the same content: fixed entry times, entries in the service's order.
- The runner also writes `dms/` next to the zip: one license zip per released file the registry declares as a Maven artifact or docker image.
- It hands their DMS coordinates to the build as the TeamCity parameter `DMS_LICENSES_ARTIFACTS_COORDINATES`, with `##teamcity[setParameter]`: `file:` URIs with `artifactId` and `classifier`, comma separated, the format `UploadArtifactsToDMS` takes.

**Part C: the naming the Delivery Portal matches on**

- License zips go to DMS as `compliance-artifacts`. DMS sets the groupId; the artifactId and classifier come from the distribution artifact:

  | Distribution artifact | License zip |
  |---|---|
  | `com.example.x:app:zip` | `app` : `licenses-zip` |
  | `com.example.x:app:tar.gz:linux` | `app` : `licenses-tar_gz-linux` |
  | image `octopusden/app-server:1.2` | `app-server` : `licenses-docker` |

- Any character outside `[A-Za-z0-9_-]` becomes `_`, because DMS accepts no other.
- An image path such as `octopusden/app/app-server:1.2` gives artifactId `app-server`, the last segment.
- Two files that would get the same artifactId and classifier (same name, different group or image path) each get their group added to the classifier: `com.a:app:zip` gets `licenses-zip-com_a`, and `team/app:1` gets `licenses-docker-team`. The portal looks for the plain classifier first, then the one with the distribution's group. No component in the 2026-12-14 run has such a clash. If two names, or their DMS file names, are still equal with the group added, or a name is another file's plain name, those files stay out of DMS and the build warns. A built image counts as the declared image only when its tag matches the declared tag.
- Only the license zips go to DMS. The HTML report stays in the build's artifacts and in the outer zip.
- Once the version is published in DMS, the upload step uploads nothing and warns, through `skipIfPublished` on `upload-artifacts` (a separate change in octopus-dms-service). A rerun keeps the license files of the first release.

**Part D: the readable report**

- `license-report.html` is one self-contained page: no script, no external file.
- From the summary: status, trust level and its reasons, counts per verdict, violations, disagreements, exceptions, missing license texts.
- From each folder's `licenses.xml`: every third-party library of each released file, with its licenses.
- Written for every finished report, also into the output directory for a TeamCity report tab. An excluded or failed report gets a short page that says why.

**Part E: publishing to DMS**

- The templates upload with DMS's own `UploadArtifactsToDMS` metarunner: `ARTIFACT_TYPE=compliance-artifacts`, `ARTIFACTS_COORDINATES=%DMS_LICENSES_ARTIFACTS_COORDINATES%`.
- Nothing to publish (excluded, failed, service down, CHECK, no declared file read) leaves the parameter empty. The plugin then logs "Artifacts coordinates are not set. Do nothing" and the step passes.
- A failed upload fails the step. In `CDRelease` that stops `Publish_Status_in_DMS`, as a failed distribution upload does today.
- The template changes are a written proposal in `design.md`. They are applied by hand.

## Affected areas

- `core`: `LicenseReportSummary.releasedFiles`, new `ReleasedFileSummary`. Additive; older clients ignore it.
- `server`: `SummaryMapper` fills `releasedFiles`.
- `runner`: the zip's layout changes. **Behavior change** for anyone reading `<component>-<version>-licenses.zip` from a build: folders become inner zips. No consumer reads it today.
- `runner/metarunners`: unchanged. Publishing uses DMS's `UploadArtifactsToDMS`.
- octopus-dms-service: `skipIfPublished` on `upload-artifacts` and `SKIP_IF_PUBLISHED` on `UploadArtifactsToDMS`, in its own change. The templates need a DMS client release that has it.
- TeamCity templates `CDRelease` and `CdReleaeChecklistValidation`: new steps, per the proposal in `design.md`.

## Out of scope

- A `licenses` artifact type in DMS: `compliance-artifacts` exists and every DMS user can read it.
- DEB and RPM distributions: the service does not read the registry's `deb` and `rpm` fields, so it has no license files for them.
- Files the service finds through Maven artifact patterns or the docker build but the registry does not declare: DMS does not publish them, so their license zip stays in the build's zip only.
- The Delivery Portal mapping: its own change, matching on the naming in Part C.
- Uploading the HTML report to DMS: the license zips are the compliance record, and a `report` would stay replaceable after publishing while the zips are not.
- Changing what the service selects to scan.

## Rollout note

- Release Checklist and `CDRelease` run the license runner with `--fail-on-not-allowed`, as the user guide states: a license that is not allowed, or nothing that could be checked, fails the release. Nothing to publish to DMS never does.
- The upload step only runs where the other DMS uploads run: `DISTRIBUTION_EXPLICIT=true`, `DISTRIBUTION_EXTERNAL=true`, `RELENG_SKIP=false`, `DISTRIBUTION_DEPLOY_DISABLED=false`.
