## 1. Released files in the summary (Decision 2)

- [x] 1.1 Failing tests for `SummaryMapper`:
  - [x] 1.1.1 every selected file is listed in listing order, with `entry`, `kind` and `declared`;
  - [x] 1.1.2 a read file's `folder` is the zip's folder name for it, including a suffixed name (`a_b_2-2`);
  - [x] 1.1.3 a file with no folder, and every file of a CHECK report, has `folder` null;
  - [x] 1.1.4 a `NOT_SELECTED` file is not listed.
- [x] 1.2 Implement:
  - [x] 1.2.1 `core/.../dto/LicenseReportSummary.kt`: `releasedFiles`, defaulted to empty; `ReleasedFileSummary`;
  - [x] 1.2.2 `SummaryMapper`: map from the inventory and the license files' folders.
- [x] 1.3 Confirm `:core`, `:license-service` tests pass. `:license-service` 147 green, `:client` 11 green (a decode test for `releasedFiles` and an unknown `kind` added), `qualityCheck` clean. `:core` has no tests.

## 2. DMS naming (Decisions 3, 4)

- [x] 2.1 Failing tests for `DmsLicenseNaming`:
  - [x] 2.1.1 the three rows of the proposal's table;
  - [x] 2.1.2 a character outside `[A-Za-z0-9_-]` becomes `_`, in artifactId and classifier;
  - [x] 2.1.3 an image with a registry host and port (`docker.example.com:5000/team/app:1.2`) gets artifactId `app`;
  - [x] 2.1.4 an image with no tag;
  - [x] 2.1.5 a `FILE_SHARE` gets no name; an undeclared Maven file gets a name but no manifest line;
  - [x] 2.1.6 two Maven files with the same pair and different groups get `-<group>` classifiers; two images with the same name and different paths get `-<path>` classifiers; a third file without a clash keeps its plain name;
  - [x] 2.1.6a an image with a longer path (`octopusden/app/app-server:1.2`) gets artifactId `app-server`;
  - [x] 2.1.7 an unknown `kind` string gets no name.
- [x] 2.2 Implement `runner/.../DmsLicenseNaming.kt`.
- [x] 2.3 Confirm the tests pass. 12 green in `DmsLicenseNamingTest`; ktlint and detekt clean.
  - [x] 2.3a (added on review) an image with no path is named as Docker Hub does, `library/<name>`, so its clash classifier is `licenses-docker-library`.

## 3. Reproducible repackaging (Decisions 1, 5)

- [x] 3.1 Failing tests for `LicensePackage`:
  - [x] 3.1.1 each Maven or image folder becomes `<artifactId>-<version>-<classifier>.zip`, any other `<folder>.zip`, its files at the root, in the service's order;
  - [x] 3.1.2 `NOT-CHECKED.txt` is kept at the top;
  - [x] 3.1.3 the HTML is at the top of the outer zip and in no inner zip;
  - [x] 3.1.4 the same folder content gives the same inner bytes on two calls;
  - [x] 3.1.5 a zip with no folder gives an outer zip with no inner zip;
  - [x] 3.1.6 an entry path with `..` or a leading `/` is rejected.
- [x] 3.2 Implement `runner/.../LicensePackage.kt`.
- [x] 3.3 Confirm the tests pass. 9 green in `LicensePackageTest`; ktlint and detekt clean.
  - [x] 3.3a (added on review) entries carry a fixed local DOS time with no zone, so two agents in different time zones write the same bytes; a backslash path is checked like a slash one.

## 4. The readable report (Decision 6)

- [x] 4.1 Failing tests for `LicensesXmlReader`:
  - [x] 4.1.1 reads group, artifact, version and license names from the service's `licenses.xml` (fixture from a real report);
  - [x] 4.1.2 a library with no license (the plugin's comment) reads as no license;
  - [x] 4.1.3 a document with a DTD or an external entity is refused.
- [x] 4.2 Failing tests for `LicenseReportHtml`:
  - [x] 4.2.1 a DONE FULL report shows trust, counts, violations, disagreements, exceptions, missing texts and each file's libraries;
  - [x] 4.2.2 a DONE CHECK report shows no per-file tables;
  - [x] 4.2.3 EXCLUDED shows the reason; FAILED shows the error;
  - [x] 4.2.4 every value is escaped: a license named `<script>` gives no script element;
  - [x] 4.2.5 the page has no `<script` and no `src=`/`href=` to another file.
- [x] 4.3 Implement `runner/.../LicensesXmlReader.kt`, `runner/.../LicenseReportHtml.kt`.
- [x] 4.4 Confirm the tests pass. 2 green in `LicensesXmlReaderTest` (fixture cut from dmp-bundle's real `licenses.xml`, 4.1.2 is its first row), 5 in `LicenseReportHtmlTest`; ktlint and detekt clean.
  - [x] 4.4a (added on review) the page also lists the released files with their kind, whether the distribution declares them and their license folder, so a reader sees why a file has no license zip.

## 5. Writing the output (Decision 7)

- [x] 5.1 Failing tests for `LicenseRunnerCommand` output, with a fake client:
  - [x] 5.1.1 DONE FULL writes the JSON, the HTML, the new zip and `dms/` with the worked example's manifest;
  - [x] 5.1.2 DONE CHECK writes the JSON and the HTML, no zip, no `dms/`;
  - [x] 5.1.3 EXCLUDED and FAILED write the JSON and the HTML, no `dms/`;
  - [x] 5.1.4 service unavailable writes nothing, and an earlier `dms/` and HTML are removed;
  - [x] 5.1.5 a clash gives both files group classifiers in the manifest;
  - [x] 5.1.6 the exit code is the same as before for every outcome.
- [x] 5.2 Implement in `LicenseRunnerCommand.write` and `removePreviousOutput`.
- [x] 5.3 Confirm `:license-runner` tests pass. 122 green, 0 failed; 5.1.6 is held by the existing exit-code tests, unchanged and green. Tests use a local HTTP server, not a fake client, like the existing ones.
  - [x] 5.3a (added on review) the HTML's per-file tables come from each folder's `licenses.xml`; one that does not parse is a warning and that file's table is left out, the run carries on.

## 6. Publish metarunner (Decision 8)

- [x] 6.1 `runner/metarunners/PublishLicenseFilesToDMS.xml`: parameters `COMPONENT_NAME`, `BUILD_VERSION`, `LICENSE_OUTPUT_DIR`, `DMS_PUBLISH_VALIDATION_LOG_FILE`; one command-line step; fails only when an upload fails.
- [x] 6.2 Run the step's script locally against a stub `mvn`:
  - [x] 6.2.1 no `dms/`: one warning, exit 0;
  - [x] 6.2.2 an empty manifest: one warning, exit 0;
  - [x] 6.2.3 three lines, the second's `mvn` fails: three calls, one build problem naming the second, exit 1;
  - [x] 6.2.3a three lines, all succeed: three calls, exit 0;
  - [x] 6.2.4 the coordinates passed: `file:///<abs>/dms/<file>?artifactId=<a>&classifier=<c>`, and no `classifier` for `-`.
- [x] 6.3 `zipMetarunners` packs both metarunners: check `metarunners.zip`. Both are in it; the publish one byte for byte, `LicenseRunner.xml` with its tokens filled in.
  - [x] 6.3a (added on review) `zipMetarunners` expanded every file as a Groovy template, which breaks on the shell's `$`; it now expands only `LicenseRunner.xml`.
  - [x] 6.2.5 (added on review) the script check is a JUnit test, `PublishLicenseFilesToDmsTest`: it reads the script out of the XML, fills in the parameters as TeamCity would, and runs it with `bash` against a stub `mvn`. 4 green.
  - [x] 6.2.5a (added on review) a published version uploads nothing: before uploading, the step reads the component's versions from DMS and skips with a warning when this one is `published`. A failed status check warns and uploads as before. Tested with a stub `curl`: published (no uploads), another version published (all uploads), the check failing (warning, all uploads), token and user/password credentials. `PublishLicenseFilesToDmsTest` 8 green.

## 7. Docs and template proposal

- [x] 7.1 `docs/`: the user guide gains the package layout, the DMS naming rule and where the HTML is. Written in the user guide's own change, which adds `docs/user-guide.md`; this branch does not touch it.
- [x] 7.2 The TeamCity proposal in `design.md` is checked against the templates once more before handing over. Both templates inherit every `DMS_*` parameter the step reads; the publish step's `COMPONENT_NAME` and `BUILD_VERSION` were missing from the proposal and are added.

## 8. Finalization

- [x] 8.1 `./gradlew build` and `./gradlew qualityCheck` green: client 11, server 147, runner 130 tests, none skipped or failed.
- [x] 8.2 The download endpoint and `LicenseFilesZip` are unchanged (diff check against the base branch).
- [x] 8.3 `runner` still depends on `client` only.
- [x] 8.4 Every risk in `design.md` is still stated.
- [x] 8.5 (added on review) the template proposal and rollout note pass `--fail-on-not-allowed`, matching the user guide The guide's DMS section, in the user guide's own change, should say that with no declared distribution artifact only the readable report is uploaded, which is what the runner does.
- [x] 8.6 (added on review) examples use `com.example` group ids: the whitelabel check rejects the company name anywhere in the repository.
