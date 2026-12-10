## 1. The two lists in the policy (Decision 11)

- [x] 1.1 Failing tests for `LicenseRegistryParser` and `LicensePolicy`:
  - [x] 1.1.1 a license on `licenses-copyright.txt` requires its holders, not its NOTICE file;
  - [x] 1.1.2 a license on `licenses-notice-file.txt` requires its NOTICE file, not its holders; one on both requires both;
  - [x] 1.1.3 a synonym merged into a listed license matches;
  - [x] 1.1.4 a name listed in another case matches the whitelisted spelling;
  - [x] 1.1.5 an unlisted license requires neither;
  - [x] 1.1.6 blank and `#` lines are ignored;
  - [x] 1.1.7 absent files: nothing required, `copyrightRequired` and `noticeFileRequired` false, `problems` names neither file;
  - [x] 1.1.8 a file with only comments lists nothing.
- [x] 1.2 Implement:
  - [x] 1.2.1 `LicenseRegistryParser`: read both files optionally, outside `OPTIONAL_FILES`;
  - [x] 1.2.2 `LicensePolicy.requiresCopyright`, `requiresNoticeFile`, `copyrightRequired`, `noticeFileRequired`;
  - [x] 1.2.3 `BitbucketLicensePolicySource.ROOT_FILES` gains both files.
- [x] 1.3 Confirm the tests pass. `LicensePolicyNoticeListsTest` 10 green, `BitbucketLicensePolicySourceTest` 11 green (one new: the lists are read from the root); `:license-policy-registry:check` (104 tests, detekt, ktlint) and `./gradlew build` green.

## 2. The `license-notices` module and its model (Decisions 1, 2)

- [x] 2.1 Set up the module:
  - `settings.gradle.kts`: `:license-notices` at `engine/notices`;
  - build file: `api(project(":license-evaluation"))` and JUnit.

  Confirm with `dependencies` that no Spring, `:core`, `:license-files`, `:license-trust` or Artifactory/Xray client is on the compile classpath. Confirmed: `:license-evaluation`, `:license-inventory`, `:license-target-registry`, `:license-policy-registry` and the Kotlin stdlib only.
- [x] 2.2 Model: `model/CopyrightNotice.kt` (`CopyrightNotice`, `NoticeOutcome`, `NoticeFile`), `CopyrightNoticeFinder`, `LookupOutcome`.
- [x] 2.3 `PackageDependencyTest`:
  - the model imports no `impl`;
  - nothing outside `impl/adapter/` imports `java.net`;
  - no `core`, Spring, client or Micrometer import anywhere.

  Green: 3 tests, with `:license-notices:check` (detekt, ktlint).

## 3. Copyright lines and holder words (Decision 4)

- [x] 3.1 Failing tests for `CopyrightLines` and `HolderWords`:
  - [x] 3.1.1 matches `Copyright`, `(c)`, `©` after comment marks `#`, `*`, `/`, `;`, `!`, `-` and whitespace; ignores `copyrighted` mid-sentence;
  - [x] 3.1.2 collapses whitespace;
  - [x] 3.1.3 rejects each template form (one case per alternative of the regex);
  - [x] 3.1.4 rejects license wording: `Copyright notice`, `copyright holders`, `copyright rights in its Contribution`, `Copyright--then`, `Copyright (C) <year>`;
  - [x] 3.1.5 rejects years only: `Copyright 2004`, `(c) 2001, 2002 -`;
  - [x] 3.1.6 rejects over 200 characters;
  - [x] 3.1.7 drops `Free Software Foundation` inside a GNU text, keeps it elsewhere;
  - [x] 3.1.8 statements are distinct, in order of appearance;
  - [x] 3.1.9 `HolderWords`: lower-cases, removes `(c)`, drops words of 2 letters or fewer and every noise word;
  - [x] 3.1.10 `covers`: shared word → true; disjoint → false; both empty → true; one empty → false.
  - [x] 3.1.11 every expected value is the prototype's own answer (`copyright_lines`, `names_someone`, `holder_words`, `covers` run on the same input), not derived from the port (added on review).
  - [x] 3.1.12 a line starting `(c)` then a space and a year (`(c) 2020 Acme`) is a statement. Found on review: the prototype's `\b` after `\(c\)` needs a letter or digit next, so it dropped these. Matching any `(c)` then a space would take the clauses license texts number `(c)` (10 lines in the registry: MPL, CDDL, Artistic), so a year must follow; that adds none. A parity difference, listed in Decision 14 (added on review).
- [x] 3.2 Implement `impl/rules/CopyrightLines.kt`, `impl/rules/HolderWords.kt`.
- [x] 3.3 Confirm the tests pass. `CopyrightLinesTest` 47, `HolderWordsTest` 9, green; `:license-notices:check` (detekt, ktlint) green.

## 4. Header holders (Decision 4)

- [x] 4.1 Failing tests for `HeaderHolders.select`:
  - [x] 4.1.1 statements without holder words form one `<unnamed>` group;
  - [x] 4.1.2 a group at exactly 1/5 of `withHeader` is kept; just under is not;
  - [x] 4.1.3 none reaches 1/5: the top group alone;
  - [x] 4.1.4 at most 5 groups, by total, descending;
  - [x] 4.1.5 each group is shown by its most frequent statement; a tie goes to the alphabetically first;
  - [x] 4.1.6 an empty tally gives no holder.
  - [x] 4.1.7 two groups with equal totals are ranked alphabetically by their shown statement, whatever the read order. Found on review: the design broke ties only between statements of one group; the prototype ranked equal groups in read order (added on review).
- [x] 4.2 Implement `impl/rules/HeaderHolders.kt`.
- [x] 4.3 Confirm the tests pass. `HeaderHoldersTest` 8, green; expected values from the prototype's `header_holders`, ties apart. `HeaderTally` added to `impl/reading/` here, as its first user. `:license-notices:check` green.

## 5. Own license files and the decision (Decisions 3, 5)

- [x] 5.1 Failing tests for `OwnLicenseFiles` and `NoticeDecider`:
  - [x] 5.1.1 own files: depth ≤ shallowest + 1; a root `LICENSE` with `META-INF/LICENSE` keeps both; a `third_party/x/y/LICENSE` is dropped;
  - [x] 5.1.2 license files name a holder → `LICENSE_FILES`, holders in file order, distinct;
  - [x] 5.1.3 cross-check adds an uncovered header holder at ≥ 1/5 of all code files;
  - [x] 5.1.4 cross-check doesn't add one under 1/5 of all code files, even at ≥ 1/5 of those with a header;
  - [x] 5.1.5 cross-check doesn't add a covered holder;
  - [x] 5.1.6 the sum counts covered statements, not files (two statements in one file count twice);
  - [x] 5.1.7 `addedFromHeaders` holds exactly the added ones, after the license-file holders;
  - [x] 5.1.8 no license-file holder, header holders → `SOURCE_HEADERS`;
  - [x] 5.1.9 neither, sources with code files → `NONE_IN_SOURCES`;
  - [x] 5.1.10 neither, package read, no sources or no code file → `NO_SOURCES`;
  - [x] 5.1.11 package not read → `UNKNOWN`;
  - [x] 5.1.12 failed read with license-file holders: `LICENSE_FILES`, no cross-check;
  - [x] 5.1.13 failed read, nothing found → `UNKNOWN`, even when the package was read;
  - [x] 5.1.14 `NOTICE` files kept for every outcome, labels included; a deep `NOTICE` is not. Unlike the prototype, which counted every `NOTICE` file of the package, copied code's included.
  - [x] 5.1.15 a failed read is `UNKNOWN` even beside code read that names nobody: the spec gives "a read failed" to `UNKNOWN`, and "none in the sources" claims every read answered. Pinned by its own test (added on review).
  - [x] 5.1.16 worked example of `design.md` (spring-core) as a test, end to end through the decider (added on review).
- [x] 5.2 Implement `impl/rules/OwnLicenseFiles.kt`, `impl/rules/NoticeDecider.kt`; `impl/reading/PackageReading.kt` (`TextFile`, `ArchiveContents`, `PackageReading`) added here, as their first user.
- [x] 5.3 Confirm the tests pass. `OwnLicenseFilesTest` 4, `NoticeDeciderTest` 15, green; `:license-notices:check` green (86 tests in the module).

## 6. Reading an archive (Decision 6)

- [x] 6.1 Failing tests for `ArchiveScanner`, on archives built in memory:
  - [x] 6.1.1 zip: license files found by name, any case and suffix (`LICENSE.txt`, `licence`, `COPYING.LESSER`, `NOTICE.md`);
  - [x] 6.1.2 tar.gz: the same;
  - [x] 6.1.3 a directory entry named `LICENSE/` is not a file;
  - [x] 6.1.4 an entry over 256 KB is skipped, also when the zip entry's size is unknown;
  - [x] 6.1.5 code headers: only code extensions, only the first 40 lines, statements cut at `all rights reserved` and the other endings, trailing ` ,` stripped, distinct per file;
  - [x] 6.1.6 code under `test/`, `tests/`, `testdata/`, `vendor/`, `third_party/`, `third-party/`, `node_modules/`, `example/`, `examples/` is skipped;
  - [x] 6.1.7 `codeFiles` counts read code files; `withHeader` those with a statement;
  - [x] 6.1.8 the tally keeps the 30 most common statements;
  - [x] 6.1.9 `codeHeaders = false` reads no code;
  - [x] 6.1.10 invalid UTF-8 is replaced, not an error;
  - [x] 6.1.11 a broken archive or a stream cut mid-body throws one typed exception the reader turns into a failed read.
  - [x] 6.1.12 `src/License.java` is a license file, as in the prototype: its name rule allows any suffix after `.`. My first test expected otherwise; kept for parity, and pinned (added on review).
  - [x] 6.1.13 a body with no zip entry is unreadable: `ZipInputStream` reads an HTML error page as an empty zip, which would have given `NO_SOURCES` (added on review).
  - [x] 6.1.14 tally ties in alphabetical order, not the prototype's first-seen order, so entry order can't change the answer (added on review).
- [x] 6.2 Implement `impl/reading/ArchiveScanner.kt` and its data classes (`ArchiveFormat`, `ArchiveUnreadable`).
  - [x] 6.2.1 tar is read with `commons-compress` 1.28.0 (`commons-compress.version` in `gradle.properties`); zip and gzip stay on the JDK. Decision 6 and the proposal's affected areas updated (added on review).
  - [x] 6.2.2 `CopyrightLines.lines` splits as Python's `splitlines()`, shared by the statements and the 40-line head (added on review).
- [x] 6.3 Confirm the tests pass. `ArchiveScannerTest` 17 (zip and tar.gz for each rule), green; `:license-notices:check` green (103 tests in the module).
  - [x] 6.3.1 a zip cut between two entries read as a whole one, since `ZipInputStream` ends there without an error. `ZipTail` keeps the body's last bytes; after the last entry the rest is read and the end record must close it. Tests: cut at the second entry's header; a whole zip with a 64 KB comment read in one large read. Parity reruns: three, each 282 or 281 same and 16 expected; in two of them `modernc.org/sqlite` 1.53.0 (a 22 MB Go zip) hit the 2-minute read limit, with Artifactory giving the 16 reads ~1.3 MB/s together, and alone it reads in 15 s with the check (added on review).

## 7. Locating and reading a package (Decisions 7, 9)

- [x] 7.1 Failing tests for `ArchiveLocator` and `PackageReader`, against an in-memory `PackageArchives`:
  - [x] 7.1.1 maven: `.jar`; on 404 `.aar`; neither → null; sources `-sources.jar`, absent → no sources;
  - [x] 7.1.2 npm, plain and scoped (`@scope/name` → `…/@scope/name/-/name-1.0.0.tgz`);
  - [x] 7.1.3 golang: capitals escaped in module and version, `v` added when missing;
  - [x] 7.1.4 pypi: project normalised, wheel preferred over sdist, `-`/`_` in the file name both match, version missing → null;
  - [x] 7.1.5 pub: `archive_url`'s path; version missing → null;
  - [x] 7.1.6 another type → null;
  - [x] 7.1.7 purl parts are URL-decoded;
  - [x] 7.1.8 reader: package read once; for maven, the jar without code headers and the sources jar with them; for other types, one read with both;
  - [x] 7.1.9 reader: a failure (not 404) on either read, or a scan error, sets `failed`, keeps what was read.
  - [x] 7.1.10 pypi: a hyphenated name matches its underscored files. The prototype's pattern never matched one; port fixes it, so `dbus-python` and `gyp-next` will differ in the parity run (added on review).
  - [x] 7.1.11 a pub `archive_url` or PyPI `href` off the Artifactory API is never followed: the adapter sends the token with every read (added on review).
  - [x] 7.1.12 maven: a failed jar read doesn't fall back to the aar, and still reads the sources jar; a package not found reads no sources, as the prototype (added on review).
  - [x] 7.1.13 pypi: `-`, `_` and `.` in a name all match one another in its file names, as PEP 503 normalises them: `zope.interface` matches `zope_interface-7.0-….whl` (added on review).
- [x] 7.2 Implement `impl/ArchiveLocator.kt`, `impl/PackageReader.kt`, `impl/port/PackageArchives.kt`.
  - [x] 7.2.1 `Located.pkg` is a list of candidates (jar, then aar): the design's single path couldn't say "else `.aar`" without opening it in the locator (added on review).
  - [x] 7.2.2 purl decoding by hand (`PercentDecoding`, in `ArchiveLocator.kt`): `java.net` is the adapter's only (`PackageDependencyTest`), and `URLDecoder` would turn `+` into a space (added on review).
  - [x] 7.2.3 pub's JSON is read by a regex on `archive_url`, not parsed: no JSON library in the module (added on review).
  - [x] 7.2.4 settled in 9.1.8. Was open: Decision 9 says a failed read is "logged once with the path", but no engine module logs and no task owns it. To settle in section 9 or 11 (added on review).
  - [x] 7.2.5 the scanner test's archive builders moved to `TestArchives`, shared with the reader test (added on review).
- [x] 7.3 Confirm the tests pass. `ArchiveLocatorTest` 12, `PackageReaderTest` 9, green; `:license-notices:check` green (124 tests in the module).

## 8. The Artifactory adapter (Decision 8)

- [x] 8.1 Failing tests for `ArtifactoryPackageArchives`, against a local `com.sun.net.httpserver.HttpServer`:
  - [x] 8.1.1 sends `Authorization: Bearer <token>` to the access URL + path;
  - [x] 8.1.2 `200` → the body as a stream; `404` → null;
  - [x] 8.1.3 `500`, `503` and a connection dropped before the headers are retried 3 times, 1 s then 2 s apart (sleep injected), then throw the read-failed exception;
  - [x] 8.1.3a a connection dropped mid-body is not retried: reading the stream throws;
  - [x] 8.1.4 `401`/`403` are not retried;
  - [x] 8.1.5 a body that stalls past the read timeout fails the read;
  - [x] 8.1.6 no exception message or log line contains the token.
  - [x] 8.1.7 a redirect fails the read and isn't followed: the JDK would send the token on to its target (added on review).
  - [x] 8.1.8 a decoded path is encoded once (space `%20`; `+` and `@` kept); the locator now decodes the links it resolves, so a pub `archive_url` with `%2B` isn't encoded twice (added on review).
  - [x] 8.1.9 the JDK client retries a GET once itself when the connection drops before the headers; the test drops twice to reach ours (added on review).
- [x] 8.2 Implement `impl/adapter/ArtifactoryPackageArchives.kt` (`ArchiveReadFailed`, a shared daemon watchdog closing a body past its deadline).
- [x] 8.3 Confirm the tests pass. `ArtifactoryPackageArchivesTest` 10, green three runs in a row; `ArchiveLocatorTest` 13; `:license-notices:check` green (135 tests in the module).

## 9. The finder: cache, sharing, pool (Decisions 9, 10, 15)

- [x] 9.1 Failing tests for `CachingCopyrightNoticeFinder`, with a fake reader:
  - [x] 9.1.1 every asked purl gets a notice;
  - [x] 9.1.2 a second `find` for the same purl reads nothing and reports `cached`;
  - [x] 9.1.3 two concurrent `find`s for one purl read once; the waiter reports `shared`;
  - [x] 9.1.4 a failed reading is returned but not cached, and reports `failed`;
  - [x] 9.1.5 the cache evicts the least recently used past its size;
  - [x] 9.1.6 reads run on the given pool, at most its size at once;
  - [x] 9.1.7 an unexpected exception from one read gives that library `UNKNOWN` and doesn't stop the others.
  - [x] 9.1.8 a failed lookup carries its problem to the listener: `Lookup(purl, outcome, problem)` replaces the bare `LookupOutcome`, and `PackageReading.problem` replaces `failed`. Settles 7.2.4: the server logs it, the module neither logs nor counts (added on review).
  - [x] 9.1.9 `shared` and `cached` are reported as soon as they are known, `read`/`failed` once read (added on review).
- [x] 9.2 Failing tests for `NoticeScope.libraries`:
  - [x] 9.2.1 `ALLOWED` with a license on `licenses-copyright.txt` → in; on `licenses-notice-file.txt` → in;
  - [x] 9.2.2 dual-licensed with one listed → in;
  - [x] 9.2.3 `INTERNAL`, `NOT_ALLOWED`, `UNKNOWN`, `UNIDENTIFIED` → out;
  - [x] 9.2.4 a checksum-only or unrecognised id → out;
  - [x] 9.2.5 an override's licenses are the ones checked;
  - [x] 9.2.6 both lists empty → empty.
- [x] 9.3 Implement `impl/CachingCopyrightNoticeFinder.kt` (public, as the inventory's `JfrogLicenseInventoryScanner`: the server's wiring builds it), `NoticeScope.kt`, `model/Lookup.kt`.
  - [x] 9.3.1 `PackageReaderTest`: the problem names the path and Artifactory's answer (added on review).
- [x] 9.4 Confirm the tests pass. `CachingCopyrightNoticeFinderTest` 7 (green five runs in a row), `NoticeScopeTest` 6, `PackageReaderTest` 10; `:license-notices:check` green (149 tests in the module).
  - [x] 9.4.1 every wait ends: a report's `report-budget` (default 10 minutes; past it a version still being read is `UNKNOWN` for that report, counted `timed_out`, and the read goes on); a read the pool refuses is `UNKNOWN` at once; `close()`, called on shutdown before the pool stops, answers every waiting report. Before, a stalled Artifactory could keep a report past the runner's 30 minutes, and a discarded read could leave reports waiting forever. Tests: `CachingCopyrightNoticeFinderTest` +3, `LicenseServiceConfigTest` +1 (added on review).

## 10. Holders in the license texts, NOTICE files, `licenses.xml` (Decisions 12, 16, 17)

- [x] 10.1 `:license-files` build: `api(project(":license-notices"))`; `PackageDependencyTest` still forbids I/O and `java.net` in `:license-files`.
- [x] 10.2 Failing tests for `CopyrightPlaceholder`:
  - [x] 10.2.1 `fill`: the `${COPYRIGHT}` line is replaced by the block;
  - [x] 10.2.2 `fill` on a text without the line: the block, a blank line, then the text unchanged;
  - [x] 10.2.3 the line matches with surrounding whitespace; `${COPYRIGHT}` inside other text doesn't match;
  - [x] 10.2.4 `strip` removes the line and one blank line after it, keeps the rest byte for byte;
  - [x] 10.2.5 `strip` of a text without the line returns it unchanged;
  - [x] 10.2.6 a text that isn't valid UTF-8 is never touched. Texts arrive decoded, so this is a text holding `U+FFFD`: `fill` answers null (companion file), `strip` returns it as is;
  - [x] 10.2.7 HTML: the block is escaped (`<`, `>`, `&`) in `<pre>`, replacing the line;
  - [x] 10.2.8 HTML without the line: right after `<body…>`, attributes kept; neither: `fill` answers null.
  - [x] 10.2.9 several placeholder lines: `strip` removes each, as the spec says; `fill` replaces the first and strips the rest. The first pass stripped only one (added on review).
- [x] 10.3 Failing tests for the holders block and `LicenseTextFiles`:
  - [x] 10.3.1 the block, byte for byte as Decision 16: name line with `:`, holders indented by two spaces, label sentences;
  - [x] 10.3.2 two MIT libraries: one `mit - mit.txt`, both named, the MIT text once;
  - [x] 10.3.3 libraries in the folder's order; only those in the notices map with that license;
  - [x] 10.3.4 a dual-licensed library is in each listed license's text;
  - [x] 10.3.5 a license not on `licenses-copyright.txt`: no block, placeholder stripped;
  - [x] 10.3.6 a listed license with no looked-up library in the folder: no block, placeholder stripped;
  - [x] 10.3.7 two licenses with one file name and different blocks: the second gets `-2`;
  - [x] 10.3.8 `texts` returns each license's file name, after deduplication;
  - [x] 10.3.9 a downloaded text is written as it came, its block in `<license> - copyright.txt`;
  - [x] 10.3.10 a listed license with no registry entry, or a failed download: the block in `<license> - copyright.txt`;
  - [x] 10.3.11 an HTML text without the line or `<body>`: the companion file;
  - [x] 10.3.12 `licenses.xml` never points at a companion file.
- [x] 10.4 Failing tests for `LicensesXml`:
  - [x] 10.4.1 `url` is the file name for a registry text and a downloaded one;
  - [x] 10.4.2 a failed download keeps its URL; no registry entry has no `url`.
- [x] 10.5 Failing tests for `NoticeFilesText` and `LicenseFilesWriter`:
  - [x] 10.5.1 the whole file for two Apache libraries, byte for byte as Decision 12's layout, each with only its own NOTICE;
  - [x] 10.5.2 an Apache library without a NOTICE has no section;
  - [x] 10.5.3 an MIT library with a NOTICE, MIT not on `licenses-notice-file.txt`: no section;
  - [x] 10.5.4 a folder with none: the one-line file;
  - [x] 10.5.5 `noticeFileRequired` false: no file in any folder;
  - [x] 10.5.6 `THIRD-PARTY.txt` is byte-identical with and without notices.
- [x] 10.6 Implement `impl/CopyrightPlaceholder.kt`, `impl/HoldersBlock.kt`, `impl/NoticeFilesText.kt`; `LicenseTextFiles` fills or strips and returns names; `LicensesXml` uses the names; `LicenseFilesWriter.write` takes `notices`.
- [x] 10.7 Update the write-license-files tests whose expected `url` was the registry path: `LicensesXmlTest.url` only; no server or runner test checked it.
  - [x] 10.7.1 `LicenseFilesWriter.write` takes `notices` with an empty default, so the server builds unchanged until section 11 passes them (added on review).
  - [x] 10.7.2 `LicenseTextFiles.texts` takes `blocks` (license → block) and returns `names`; the writer decides which libraries go in each block, so `LicenseTextFiles` stays about files (added on review).
- [x] 10.8 Confirm the tests pass. `CopyrightPlaceholderTest` 12, `HoldersBlockTest` 1, `LicenseTextFilesTest` +5, `LicensesXmlTest` +1, `LicenseFilesWriterNoticesTest` 10; `:license-files:check` green (86 tests), `:license-notices:check` green, server `EvaluatingLicenseReportGeneratorTest` 7 green.
  - [x] 10.8.1 `THIRD-PARTY-NOTICES.txt` names the libraries on the list whose package could not be read, as not checked; before, they were left out, and the file could say no dependency has a NOTICE. `LicenseFilesWriterNoticesTest` +2 (added on review).
  - [x] 10.8.2 "not checked" follows whether the package itself was read (`CopyrightNotice.packageRead`), not the outcome: a jar that failed while its `-sources.jar` named a holder was left out, and one read whose sources failed was listed. `NoticeDeciderTest` +2, `LicenseFilesWriterNoticesTest` +2 (added on review).

## 11. The server (Decisions 13, 15)

- [x] 11.1 Failing tests:
  - [x] 11.1.1 `EvaluatingLicenseReportGenerator`, `FULL`: the finder is asked for `NoticeScope`'s libraries, and the writer gets its answer;
  - [x] 11.1.2 `CHECK`: the finder is never called;
  - [x] 11.1.3 the lookup listener counts `license.notices.lookups{outcome}`;
  - [x] 11.1.4 properties: `license-service.notices.read-threads`, `cache-size`, `read-timeout` with their defaults.
- [x] 11.2 Implement: `LicenseServiceProperties.notices` (`NoticesProperties`, also in `application.yaml`), the finder bean, the generator change.
  - [x] 11.2.1 the finder and its read pool live in their own `NoticesConfig`, as `OwnershipConfig` and `AssessmentConfig` do: in `LicenseServiceConfig` they put it over detekt's function limit (added on review).
  - [x] 11.2.2 `NoticeLookupMetrics` counts `license.notices.lookups{outcome}` and logs each failed read once with its problem, settling Decision 9's log line (9.1.8) (added on review).
  - [x] 11.2.3 the repository of each package type is `license-service.notices.repositories.<type>`, required from Spring Cloud Config, not hard-coded; `ArchiveLocator` takes them as `PackageRepositories`; the service doesn't start without one, naming it (added on review).
- [x] 11.3 Confirm `./gradlew build` passes. Server: `EvaluatingLicenseReportGeneratorTest` +2, `LicenseServiceConfigTest` +2, `NoticeLookupMetricsTest` 1; `:license-service:check` green (137 tests); `./gradlew build` successful.

## 12. Parity with the prototype (Decision 14)

- [x] 12.1 `parityTest` source set and task in `:license-notices`, as in `:license-inventory` (never in `check`, excluded from Kover).
- [x] 12.2 `PrototypeParityTest`: 300 versions sampled from `notices/libraries.csv` of `2026-12-07-fresh`, seed fixed, proportional per source; compare outcome and holders; list the expected differences of Decision 14 apart from the unexpected.
  - [x] 12.2.1 the `parityTest` compilation is associated with `main`, so it reads through the module's internal reader and counts requests and bytes with a wrapping `PackageArchives` (added on review).
  - [x] 12.2.2 the expected differences also cover the PyPI hyphen fix (7.1.10); every other difference fails the test and is listed in `build/parity/report.md` (added on review).
- [x] 12.3 Run it. Record here: agreed, expected differences, unexpected differences and their cause, requests, bytes, time.
  - 298 versions (the per-source rounding of 300), seed 3248: 282 same, 16 expected differences, 0 unexpected; every lookup `READ`.
  - Expected: 12 `CLEARLYDEFINED`/`NEAREST` rows became a label; 1 `(c) <year>` holder added; 1 tie with another statement; 2 tied holders reordered.
  - Cost: 543 requests, 260 MB, 87 s at 16 reads. Versus the prototype's ~7 requests and ~450 KB per version: ~1.8 requests and ~870 KB, since whole jars are streamed (13.3).
  - [x] 12.3.1 the first run had 2 unexpected differences (`vertx-web-common` 4.5.20, `cache-ri-impl` 1.1.1): the same holders in another order. Each pair heads equally many files; Decision 4 orders them alphabetically, the prototype by read order. Added to Decision 14's expected differences and to the test (added on review).

## 13. Docs

- [x] 13.1 `docs/architecture.md`:
  - the module in the diagram and the table (owns / may depend on / must never depend on);
  - its rule ("reads Artifactory only, never judges, a failed read is a label");
  - the request flow (`FULL`: notices between evaluation and files);
  - the metric under Health and metrics.
  - [x] 13.1.1 also: `license-files` may depend on `license-notices` (its model only); the generator's lines under Inside the server and Boundaries name the lookup (added on review).
- [x] 13.2 `CLAUDE.md`: `notices` in the `engine/` list.
  - [x] 13.2.1 `CLAUDE.md` also names `:license-notices:parityTest` (added on review).
- [x] 13.3 `docs/tech-debt/008-read-jars-by-range.md`: whole jars are streamed; when and how to switch to Range reads (acceptance: parity bytes, Go remotes that ignore Range).
  - [x] 13.3.1 listed in `docs/tech-debt/README.md`; `design.md` Decision 6, Out of Scope and the first-report risk cite it, the risk with the measured cost (added on review).

## 14. Finalisation

- [x] 14.1 `./gradlew build` and `./gradlew qualityCheck` are green.
- [x] 14.2 Out of scope holds:
  - no ClearlyDefined or nearest-version code (grep);
  - `core`, `client` and `runner` are unchanged (diff);
  - `THIRD-PARTY.txt` is unchanged (10.5.6); `licenses.xml` changed only its `url` (10.4).
  - Checked: `ClearlyDefined` and `NEAREST` appear only in the parity test, as the prototype's dropped sources; `core`, `client`, `runner` and `ThirdPartyText.kt` have no diff; `LicensesXml.kt` changed only how `url` is chosen.
- [x] 14.3 The risks in `design.md` still hold, or say why they don't.
  - [x] 14.3.1 all hold; the first-report cost now carries the measured numbers (13.3.1). New: the license plugins ship the same registry texts, so they show `${COPYRIGHT}` once the registry uses it (added on review).
- [x] 14.4 No `TODO`; deferred work has a `TD-NNN`. Checked: no `TODO` or `FIXME` added; the one deferral, Range reads, is TD-008.
  - [x] 14.4.1 `.release-line` 1.0 → 1.1: `licenses.xml`'s `<url>` changes meaning and a setting is now required; no consumer of the old `<url>` is known (added on review).
- [ ] 14.5 The license registry change is prepared as its own PR in that repository and named in this PR's description:
  - `licenses-copyright.txt` with the notice and intact licenses; `licenses-notice-file.txt` with Apache-2.0 and GWT;
  - each text's own copyright placeholder line replaced by `${COPYRIGHT}` (MIT, MIT-0, 0BSD, BSD-2-Clause, BSD-3-Clause, UPL-1.0, and any other found at the top of a text).
  - [x] 14.5.1 done as separate work after this PR; a draft is prepared, uncommitted, in a worktree of `LCTRL/license-registry` on branch `OCTOPUS-3248` from `master`: both lists; `${COPYRIGHT}` in MIT, MIT-0, BSD-2-Clause, BSD-3-Clause and OpenBSD (found at the top of its text), and in ICU and EDL-1.0 in place of the sample holder's paragraph, outside any `<p>` (added on review).
  - [ ] 14.5.2 0BSD and UPL-1.0 exist only on the unmerged `LCTRL-222` branch: their placeholder lines (`Copyright (C) YEAR by AUTHOR EMAIL`, `Copyright (c) [year] [copyright holders]`) are replaced once it is merged. The lists already name UPL-1.0, Plexus, JDOM and Artistic-2.0 from it; a name nothing matches changes nothing (added on review).
