## Context

**What exists today**

- `LicenseAssessment` (`:license-evaluation`) holds every counted library with:
  - its `PackageId`;
  - its verdict (`ALLOWED`, `NOT_ALLOWED`, `UNKNOWN`, `UNIDENTIFIED`, `INTERNAL`);
  - its canonical licenses, after any override;
  - `foundIn`, the released files it was found in.
- `LicensePolicy` (`:license-policy-registry`) is read from five root files of the license registry. A missing optional file is recorded as a policy problem, which the `license.policy.problems` gauge alerts on.
- `LicenseFilesWriter` (`:license-files`) writes one folder per released file that was read: `THIRD-PARTY.txt`, `licenses.xml` and the license texts. It reads nothing. The server downloads texts at a URL first and pushes them in (license files design, D1).
- `EvaluatingLicenseReportGenerator` (`server`) for a `FULL` report: scan → evaluate → grade → download texts → write files. A `CHECK` report writes no files.
- `:license-inventory` is the only module that reads Artifactory, through `ArtifactStore`. It finds stored files by AQL and reads repository paths through the Artifactory client. It has no notion of npm, Go, PyPI or pub API paths.

**The prototype this ports.** `notice_probe.py` in `cdd-sandbox/test-license`, branch `OCTOPUS-3248`, ran on 6,974 library versions:

- four layers: license files, source headers, ClearlyDefined, nearest version;
- this change keeps the first two (see proposal, "Not done").

## A worked example (figures illustrative)

`pkg:maven/org.springframework/spring-core@6.1.3`, licenses `[Apache-2.0]`, verdict `ALLOWED`. `Apache-2.0` is on `licenses-notice-file.txt`.

1. **Read the package** `maven-virtual/org/springframework/spring-core/6.1.3/spring-core-6.1.3.jar`, streamed:
   - license files: `META-INF/LICENSE.txt` and `META-INF/NOTICE.txt`, both at depth 1, so both are its own;
   - `LICENSE.txt` is the Apache license text: no line names a holder (`Copyright [yyyy] [name of copyright owner]` is a template);
   - `NOTICE.txt`: `Copyright (c) 2002-2024 Pivotal, Inc.`.
2. **Read the sources** `…/spring-core-6.1.3-sources.jar`, streamed. Of 1,013 code files, 1,002 have a copyright line in their first 40 lines:
   - `Copyright 2002-2024 the original author or authors.` heads 640 files;
   - `Copyright 2002-2023 the original author or authors.` heads 210 files;
   - `Copyright 2002-2022 the original author or authors.` heads 152 files.

   All three have no holder words, so they form one group, `<unnamed>` (1,002 files).
3. **Layer 1 holds**: the license files name `Pivotal`.
4. **Cross-check**: `<unnamed>` is not covered by `Pivotal` (its words are empty, Pivotal's aren't). 5 × 1,002 ≥ 1,013, so the holder heads at least 1 in 5 of all code files: it is added.
5. **Result**: `LICENSE_FILES`, with these holders (shipped only if Apache-2.0 is also on `licenses-copyright.txt`; its `NOTICE.txt` ships because it is on `licenses-notice-file.txt`):
   - `Copyright (c) 2002-2024 Pivotal, Inc.`
   - `Copyright 2002-2024 the original author or authors.` (added from the headers)

   `NOTICE.txt`'s text is kept.

## Goals / Non-Goals

**Goals:**

- every `ALLOWED` library with a package URL whose license is on `licenses-copyright.txt` is named, with its copyright lines or the reason there are none, in that license's text file of its folder, or in its `- copyright.txt` file when the text can't take them (Decision 16);
- every `ALLOWED` library with a package URL whose license is on `licenses-notice-file.txt` and that has a `NOTICE` file gets it in its folder's `THIRD-PARTY-NOTICES.txt`;
- the same results as the prototype's first two layers on the same versions, apart from the differences listed in Decision 14;
- a `FULL` report of a typical component takes at most a few minutes more the first time, and close to nothing once its versions are cached;
- no new system: Artifactory only, which the service already reads.

**Non-Goals:**

- **Being the record of a library's notice.** The service stores nothing. A wrong or missing holder is fixed at its source, or later by a precompute into the license registry.
- **Proving a holder is right.** The layers pick the best evidence the package itself carries. Bundled third-party code may be over-attributed, which is accepted as legally safe.
- **Changing `THIRD-PARTY.txt`, or which license text files a folder holds.** `licenses.xml` changes only its `<url>` (Decision 17); a license text gains its holders block or loses its placeholder line, and a `- copyright.txt` file is added only where a text can't take the block (Decision 16).

## Decisions

### 1. A new engine module, `:license-notices`, reading Artifactory only

- `engine/notices`, `:license-notices`, depends on `:license-evaluation` (its model, and through it the inventory's and the policy's). It never depends on `core`, `server`, Spring, `:license-files` or `:license-trust`.
- **Not in `:license-inventory`:**
  - which libraries need a notice depends on the verdict and the policy, which the inventory must never see;
  - the inventory also runs for a `CHECK`, which needs no notice.
- **Not in `:license-files`:** that module reads nothing (license files design, D1), and stays that way.
- Like the inventory, it keeps logic apart from I/O:
  - `impl/rules/` and `impl/reading/` are pure;
  - `impl/adapter/` is the only code that makes a call.

### 2. Read, then decide: per library version, nothing pulled mid-decision

- Each version is decided only from what was read for it. With the nearest version gone, no version depends on another.
- So the flow is push-shaped: read each version's archives into a `PackageReading`, then `NoticeDecider.decide(reading)` returns its `CopyrightNotice`.
- The cache (Decision 10) keeps the decided notice, not the reading: it is smaller, and it is all a report needs.

```kotlin
// model/ (public)
enum class NoticeOutcome { LICENSE_FILES, SOURCE_HEADERS, NONE_IN_SOURCES, NO_SOURCES, UNKNOWN }
data class CopyrightNotice(
    val outcome: NoticeOutcome,
    val holders: List<String>,          // license-file lines first, then those added from headers
    val addedFromHeaders: List<String>, // the subset of holders the cross-check added
    val noticeFiles: List<NoticeFile>,
    val packageRead: Boolean,           // the package itself was read, so noticeFiles is known
)
data class NoticeFile(val path: String, val text: String)

// public entry points
object NoticeScope { fun libraries(assessment: LicenseAssessment, policy: LicensePolicy): Set<PackageId.Purl> }
interface CopyrightNoticeFinder { fun find(libraries: Set<PackageId.Purl>): Map<PackageId.Purl, CopyrightNotice> }

// impl/rules/ (pure)
internal object CopyrightLines { fun of(text: String): List<String>; fun namesSomeone(statement: String): Boolean }
internal object HolderWords { fun of(statement: String): Set<String>; fun covers(a: String, b: String): Boolean }
internal object HeaderHolders { fun select(tally: HeaderTally): List<String> }
internal object OwnLicenseFiles { fun of(files: List<TextFile>): List<TextFile> }
internal object NoticeDecider { fun decide(reading: PackageReading): CopyrightNotice }

// impl/reading/ (pure over a stream)
internal enum class ArchiveFormat { ZIP, TAR_GZ }
internal class ArchiveUnreadable(cause: Exception) : IOException
internal object ArchiveScanner { fun scan(stream: InputStream, format: ArchiveFormat, codeHeaders: Boolean): ArchiveContents }
internal data class TextFile(val path: String, val text: String)
internal data class ArchiveContents(val licenseFiles: List<TextFile>, val headers: HeaderTally?)
internal data class HeaderTally(val codeFiles: Int, val withHeader: Int, val lines: Map<String, Int>)
internal data class PackageReading(
    val pkg: ArchiveContents?,      // null: the package was not found or not read
    val sources: ArchiveContents?,  // null: no source code was found or read
    val problem: String?,           // why a read failed (not a 404), naming the path: decide, but never cache; `failed` = problem != null
)

// impl/ (I/O, orchestration)
internal interface PackageArchives { fun open(path: String): InputStream? }   // impl/port/; null: 404, IOException: failed
internal class ArchiveLocator(archives: PackageArchives) { fun locate(purl: PackageId.Purl): Located? }
internal data class Located(val pkg: List<ArchivePath>, val sources: ArchivePath?)   // pkg: first that exists; sources null: the package is its own source
internal data class ArchivePath(val path: String, val format: ArchiveFormat)
internal class PackageReader(locator: ArchiveLocator, archives: PackageArchives) { fun read(purl: PackageId.Purl): PackageReading }
class CachingCopyrightNoticeFinder internal constructor(                             // cache, sharing, the read pool
    reader: (PackageId.Purl) -> PackageReading, cacheSize: Int, pool: ExecutorService, listener: (Lookup) -> Unit,
) : CopyrightNoticeFinder {
    // what the server calls: builds the reader over ArtifactoryPackageArchives
    constructor(access: ArtifactoryAccess, readTimeout: Duration, cacheSize: Int, pool: ExecutorService, listener: (Lookup) -> Unit)
}
enum class LookupOutcome { READ, CACHED, SHARED, FAILED }
data class Lookup(val purl: PackageId.Purl, val outcome: LookupOutcome, val problem: String?)
internal class ArtifactoryPackageArchives(access: ArtifactoryAccess, timeout: Duration) : PackageArchives
```

### 3. Two layers, and the cross-check

`NoticeDecider.decide(reading)`:

1. **License files.** `own = OwnLicenseFiles.of(reading.pkg.licenseFiles)`. The holders are the distinct `CopyrightLines.of(text)` of each own file, in file order.
2. **Cross-check**, when the license files name a holder and the headers were read:
   - `candidates = HeaderHolders.select(tally)`;
   - a candidate `x` is **added** when no license-file holder `covers` it, and `5 × Σ { n : (line, n) ∈ tally.lines, covers(line, x) } ≥ tally.codeFiles`;
   - the threshold is against **all** code files, not only those with a header, so a holder of a few copied files (Go Authors, Google in jackson) is not added;
   - the sum counts statements, as the prototype did. It is kept for parity, even though one file with two covered statements counts twice.
3. **Source headers**, when the license files name no holder: `HeaderHolders.select(tally)`, if not empty.
4. **Labels**, when both are empty (Decision 5).

- `NOTICE` files (`(^|/)NOTICE([._-][^/]*)?$`, case-insensitive) among the own files are kept as `noticeFiles` for every outcome, a label included.
- **Own files:** depth = the number of `/` in the path. Keep files with depth ≤ (lowest depth among the license files) + 1. Deeper ones belong to copied code (`META-INF/LICENSE` is own; `META-INF/maven/…/third_party/x/LICENSE` is not).

### 4. Copyright lines, exactly as the prototype

Shared by both layers (`CopyrightLines`, `HolderWords`):

- **A line:** `^[\s#*/;!-]*((?:copyright|\(c\))\b.*|\(c\)(?=\s*\d).*|©.*)$`, case-insensitive. The statement is group 1 with whitespace collapsed and trimmed.
  - One difference from the prototype, whose `(?:copyright|\(c\)|©)\b` dropped `(c) 2020 Acme`: `\b` after `)` needs a letter or digit next. Here `(c)` then a space counts when a year follows. Any `(c)` then a space would match the clauses license texts number `(c)`: 10 such lines in the registry's texts (MPL, CDDL, Artistic), none with the year rule.
- **`namesSomeone(s)`:**
  - ≤ 200 characters;
  - no template: `\[yyyy\]|<year>|\{yyyy\}|\byyyy\b|<copyright holders?>|\[name of copyright owner\]|<owner>|<(name of )?author>|\{name of copyright owner\}|\[fullname\]`;
  - does not match `^(?:copyright|\(c\)|©)\s*(notice|holders?|owners?|license|licence|law|act|and|statement|protection|rights|the above|by the|is|in|to|of|for|this|that|<|\[|\{|-|$)`;
  - not empty after stripping `^(copyright|\(c\)|©|[\s\d,.;:–-])*`.

  All of these are case-insensitive.
- **GNU texts:** in a text matching `GNU (LESSER |LIBRARY |AFFERO )?GENERAL PUBLIC LICENSE`, a statement naming `free software foundation` is dropped: it is the license document's own copyright.
- **Statements are distinct per text**, in order of appearance.
- **Headers:** `CopyrightLines.of` runs on the file's first 40 lines. Then each statement is cut at `\s+(all rights reserved|use of this source|licensed under|this (file|program|library) is|see the|spdx-license-identifier)\b.*$`, trailing ` ,` is stripped, it is checked with `namesSomeone` again, and it is made distinct per file.
- **`HolderWords.of(s)`:**
  - lower-case, `(c)` removed;
  - words matching `[a-z][a-z0-9]+`, longer than 2;
  - minus `copyright inc ltd llc gmbh corp corporation the and all rights reserved authors contributors other others original author present com org www http https software project its affiliates`.
- **`covers(a, b)`:** when both word sets are non-empty, they share a word; otherwise both are empty.
- **`HeaderHolders.select(tally)`:**
  - group `tally.lines` by `HolderWords.of`, where an empty set is the `<unnamed>` group (it keeps "the original author or authors");
  - rank the groups by total count, descending; equal totals by their shown statement, alphabetically;
  - keep each group whose total × 5 ≥ `tally.withHeader`, or else the top group alone;
  - keep at most 5 groups;
  - show each group by its most frequent statement. Ties go to the alphabetically first, so the output doesn't depend on read order.
- `HeaderTally.lines` keeps the 30 most common statements, as the prototype did. The cross-check sum is computed over them.

### 5. Three labels, and nothing after them

| Outcome | When |
|---|---|
| `NONE_IN_SOURCES` | sources read, `codeFiles > 0`, no holder |
| `NO_SOURCES` | the package was read, but no code file was found (Maven: no `-sources.jar`, or one with no code) |
| `UNKNOWN` | the package was not found, not read, or a read failed, and no holder came from what was read |

- They are labels only: the library is named in its license text with the label in words instead of a copyright line (Decision 16), and nothing else is looked up.
- A read that failed but still produced holders (the jar was read, the sources failed) keeps them. The cross-check simply doesn't run.

### 6. Each archive is read once, as a stream

- `ArchiveScanner` walks the entries of a `ZipInputStream` (jar, aar, Go zip, wheel) or a gzip + tar stream (npm, pub, sdist).
- It keeps two things:
  - **license files** (`(^|/)(LICEN[CS]E|COPYING|COPYRIGHT|NOTICE)([._-][^/]*)?$`, case-insensitive), as text;
  - with `codeHeaders`, **the first 40 lines of each code file**:
    - code is `\.(java|kt|scala|groovy|go|js|mjs|cjs|ts|py|dart|c|h|cc|cpp)$`;
    - files under `(^|/)(tests?|testdata|vendor|third[_-]party|node_modules|examples?)/` (case-insensitive) are skipped;
    - only the tally of statements is kept, never the lines themselves.
- **256 KB cap per file:** an entry is read up to 256 KB + 1 byte and skipped when larger. A zip stream often doesn't know an entry's size before reading it. Code files are counted only when read.
- Text is decoded as UTF-8, with replacement characters.
- **Tar through `commons-compress`**, the module's one library: the JDK reads zip and gzip but not tar, and the tars of npm, pub and sdist use pax and GNU long names, which a hand-written reader would have to cover.
- The tally keeps the 30 most common statements, ties in alphabetical order (the prototype kept the first seen), so the answer doesn't depend on entry order.
- Any I/O error while walking the body becomes one `ArchiveUnreadable`. A body with no zip entry at all counts too: `ZipInputStream` reads a body that isn't a zip as an empty one. So does a zip cut between two entries, which `ZipInputStream` reads as one that ended: after the last entry the rest of the body is read, and its end record must close it.
- The name rule is the prototype's, quirks included: `src/License.java` is a license file.
- **No HTTP Range.** The prototype read jars by Range (central directory, then the license entries). A stream needs no seeking and no Go workaround (Go remotes ignore Range), at the cost of downloading whole jars. Range reads are deferred to [TD-008](../../../docs/tech-debt/008-read-jars-by-range.md), to pick up if the bytes hurt.
- Memory per read: the kept texts (license files ≤ 256 KB each, usually a few KB) and the tally. Nothing is held per archive byte.

### 7. Where each package type is read from

`ArchiveLocator`, through the Artifactory root URL. Each type's repository is a setting, `license-service.notices.repositories.<maven|npm|golang|pypi|pub>`, from Spring Cloud Config like `ownership`: the names are the company's Artifactory layout, so none is in the code, and the service doesn't start without all five. The table uses the prototype's (`maven-virtual`, `npm`, `go-virtual`, `pypi`, `pub-virtual`):

| Type | Package | Sources |
|---|---|---|
| maven | `maven-virtual/<group as path>/<artifact>/<v>/<artifact>-<v>.jar`, else `.aar` (first that exists) | the same with `-sources.jar`; none if absent |
| npm | `api/npm/npm/<name>/-/<last segment of name>-<v>.tgz` | the package |
| golang | `api/go/go-virtual/<escaped module>/@v/<escaped v>.zip`; escape: each capital → `!` + lower-case; `v` prefixed if missing | the package |
| pypi | `api/pypi/pypi/simple/<project normalised: [-_.]+ → -, lower>/` index; the files whose name matches `<name, each run of -_. as [-_.]+>-<v>(-\|.tar.gz\|.zip)`, wheel first | the package |
| pub | `api/pub/pub-virtual/api/packages/<name>` JSON; `archive_url` of the version, its path | the package |

- The name and version are URL-decoded from the purl first.
- "Exists" for Maven is the open itself: the reader opens `.jar` and, on 404, `.aar`. There is no separate `HEAD`.
- Any other type: `Located` is null, giving `UNKNOWN`. Docker image layers and OS packages are never counted (evaluation), so they never get here.
- PyPI: `-`, `_` and `.` in the name match one another in a file name, as PEP 503 normalises them (`zope.interface` → `zope_interface-7.0-….whl`). The prototype's pattern escaped `-` before swapping it, so it never matched a hyphenated name (`dbus-python`, `gyp-next` were "version not in the index"); the port matches them.
- PyPI files other than `.whl`, `.zip` and `.tar.gz` are not read.
- pub: the version's `archive_url` is the one ending `/versions/<version>.tar.gz`, Artifactory's form, found with a regex: the module has no JSON parser.
- A link off the Artifactory API (another host, or outside the type's API path) is never followed, so the token can't be sent elsewhere.
- Maven: when the jar's read fails (not a 404), the aar isn't tried: the jar's answer is unknown, not absent.

### 8. Plain HTTP to Artifactory, not the Artifactory client

- `ArtifactoryPackageArchives` uses the JDK `HttpClient` with the `ArtifactoryAccess` URL and token the inventory already gets.
- **Why not the client:**
  - the npm, Go, PyPI and pub reads use Artifactory API paths, not repository paths;
  - the body has to arrive as a stream the scanner reads as it comes;
  - `LicenseTextDownloader` already reads over the JDK client, so there is no new dependency.
- **Answers:**
  - `200` returns the body stream;
  - `404` returns null (not found);
  - anything else, a timeout or a broken connection before the answer's headers: tried 3 times, 1 s then 2 s apart (as `JfrogCalls`), then the read failed.
  - Once the body is streaming, the scanner has consumed part of it, so a break mid-body is not retried: the read failed (Decision 9).
- **Timeouts:** connect 10 s. The whole read of one archive is bounded by `license-service.notices.read-timeout` (default 2 min): one slow archive can't hold a read thread.
- **The token never leaves the adapter:** no log line, exception message or notice carries it.
- **Redirects are not followed;** a redirect fails the read. The JDK client would resend the token to wherever it points.
- `429` is retried like a server error, as the prototype did.
- Paths arrive decoded (`PackageArchives`); the adapter encodes them once, so an index's escaped link isn't encoded twice.
- The read timeout covers the body too: past it, a watchdog closes the stream under its reader, which wakes a read blocked on a stalled body.

### 9. A failed read never fails the report

- An archive that cannot be read (Decision 8) makes the reading `failed`. The decider still runs on what was read (Decision 5).
- Any error while scanning a body (not a zip, a truncated tar, a connection cut mid-body) is a failed read too, logged once with the path. A body cut mid-stream can't be told apart from a broken archive, so neither is cached; a truly broken archive costs one read per report, which is rare.
- `find` itself throws nothing for a library. A report finishes with whatever notices were found, as with a text that could not be downloaded (license files design, D7).

### 10. Cached per version, shared while in flight, read by one pool

- `CachingCopyrightNoticeFinder` keeps decided notices in an LRU map keyed by purl, bounded by `license-service.notices.cache-size` (default 20,000 versions).
  - A released version's files never change, so an entry never expires.
  - A typical entry is under 1 KB; a `NOTICE` text can add a few KB.
- **A failed reading is never cached:** the next report tries again.
- **Shared while in flight:** two reports that need the same version wait for one read, as `LicenseTextDownloader` does.
- **One read pool per process** (`license-service.notices.read-threads`, default 16) serves every report. The load on Artifactory doesn't grow with `generation-threads`. A report submits its uncached versions and waits for all of them.
- A restart empties the cache. The first report after it pays the reads again.
- **Every wait ends:**
  - a report waits at most `license-service.notices.report-budget` (default 10 minutes) for all its versions. Past it, a version still being read is `UNKNOWN` for that report, and the read goes on, for later reports. Retries alone could keep a report waiting past the runner's 30 minutes when Artifactory accepts connections but doesn't answer;
  - a read the pool refuses is `UNKNOWN` at once, and the version is let go;
  - on shutdown the finder is closed before the pool: every report still waiting gets `UNKNOWN`, and a later one gets it without reading. Otherwise a read the pool discards would leave its reports waiting forever.

### 11. Which licenses: two lists in the license registry

- Two new root files, read like `licenses-whitelist.txt`: one name per line, blanks and `#` comments ignored.
  - `licenses-copyright.txt`: the libraries' holders ship in the license text (Decision 16).
  - `licenses-notice-file.txt`: the libraries' `NOTICE` files ship (Decision 12).
  - Two lists, not one, because the obligations differ: MIT asks for the copyright line with its text; Apache-2.0 asks for the `NOTICE` file. A license may be on both.
- `LicensePolicy.requiresCopyright(license)` and `requiresNoticeFile(license)` canonicalise the name (merges, exact first, then ignoring case) and check it against the canonicalised list.
- `LicensePolicy.copyrightRequired` / `noticeFileRequired` are true when the list names any license.
- **An absent file is not a problem:** absence is the deliberate "off" state before rollout, and the problems gauge alerts above 0. `BitbucketLicensePolicySource.ROOT_FILES` gains both names, and `LicenseRegistryParser` reads them optionally, outside `OPTIONAL_FILES`.
- **`NoticeScope.libraries`:** verdict `ALLOWED`, an id that is a `PackageId.Purl`, and any of its (canonical, post-override) licenses on either list.
  - A dual-licensed library with one license on a list is looked up.
  - `INTERNAL`, `NOT_ALLOWED`, `UNKNOWN` and `UNIDENTIFIED` are never looked up.
  - One lookup gives both the holders and the `NOTICE` files; which of them ships is decided per license when writing (Decisions 12, 16).

### 12. `THIRD-PARTY-NOTICES.txt`: NOTICE files only, one section per library

- Written by `:license-files` (`impl/NoticeFilesText`), beside `THIRD-PARTY.txt`, only when `policy.noticeFileRequired`.
- One section per library of the folder that has a notice in the map, a license on `licenses-notice-file.txt`, and at least one own `NOTICE` file; in the folder's library order. Each section holds only that library's own `NOTICE` texts, verbatim.
- `LicenseFilesWriter.write` gains `notices: Map<PackageId.Purl, CopyrightNotice>` (empty for none).
- Layout:

  ```

  NOTICE files of 2 third-party dependencies.

  ================================================================================
  spring-core (org.springframework:spring-core:6.1.3)
  NOTICE (META-INF/NOTICE.txt):
  Spring Framework 6.1.3
  Copyright (c) 2002-2024 Pivotal, Inc.
  …

  ================================================================================
  commons-io (commons-io:commons-io:2.15.1)
  NOTICE (META-INF/NOTICE.txt):
  Apache Commons IO
  Copyright 2002-2023 The Apache Software Foundation
  ```

  - The name line is `NoticeLine.nameAndId`, the same as `THIRD-PARTY.txt`.
  - Each `NOTICE` text ends with a newline.
- A folder with no such library gets the one line `No third-party dependency of this file has a NOTICE file to ship.`
- A library with a license on the list whose package itself was not read (`CopyrightNotice.packageRead` false, whatever its outcome: a Maven jar can fail while its `-sources.jar` names a holder) is named after the sections, under `Not checked for a NOTICE file, the package could not be read:`, so it never reads as one without a `NOTICE`. With such a library and no section, the heading is `No NOTICE file in the third-party dependencies of this file that could be read.` instead of the one line above.
- Holders are not repeated here; they are in the license texts (Decision 16).
- `:license-files` adds `api(project(":license-notices"))` for the model. Its package test keeps forbidding `java.net` and I/O in `:license-files` itself.

### 13. Only in a `FULL` report, between evaluation and files

`EvaluatingLicenseReportGenerator`, `FULL` only:

```kotlin
val notices = finder.find(NoticeScope.libraries(assessment, policy))
writer.write(assessment, policy, downloader.download(writer.textsToDownload(assessment, policy)), notices)
```

- `CHECK` is unchanged.
- The finder is built in its own `NoticesConfig` from the main Artifactory's URL and token and the new `license-service.notices.*` settings (`read-threads` 16, `cache-size` 20000, `read-timeout` PT2M; `repositories.*` required, Decision 7), with its read pool, shut down with the context.

### 14. Parity with the prototype

- A `parityTest` in `:license-notices` (real Artifactory, never in `check`, like the inventory's):
  - takes a sample of `notices/libraries.csv` from the run `2026-12-07-fresh`, each source in proportion, 300 versions, seed fixed;
  - compares `outcome` and `holders`.
- **Expected differences, not failures:**
  - rows the prototype filled from `CLEARLYDEFINED` or `NEAREST` become one of the labels. Over the whole run that gives: license files 3,093, source headers 2,693, `NONE_IN_SOURCES` 803, `NO_SOURCES` 311, `UNKNOWN` 74;
  - archives over 30 MB, which the prototype didn't read, are now read: `UNKNOWN`/`NO_SOURCES` may become a holder;
  - a tie between equally frequent statements may pick another representative (Decision 4);
  - holders heading equally many files come in alphabetical order, where the prototype kept read order (Decision 4);
  - a holder written `(c) <year> <name>` is now found (Decision 4).
- Anything else is a difference to explain before merging.

### 15. Counted in `server`, as every per-request dependency

- `license.notices.lookups{outcome}`, one count per version a report asks for:
  - `read`: read now;
  - `cached`;
  - `shared`: waited for another report's read;
  - `failed`: a read failed, was refused, or the service was stopping;
  - `timed_out`: the report stopped waiting past its budget (Decision 10); the read itself is counted when it ends.
- An alert watches `failed`, as the texts' downloads.
- `:license-notices` knows nothing of Micrometer or logging. The finder takes a listener `(Lookup) -> Unit`: the version, its outcome and, for `failed`, the problem (the path read and Artifactory's answer). The server counts each and logs each problem once, which is Decision 9's log line.

### 16. The holders go into the license text, once per license per folder

- The registry marks where a license's copyright notice goes with a line whose trimmed content is exactly `${COPYRIGHT}`.
  - One fixed token, so no per-license pattern lives in the code.
  - It is written in the registry change (proposal, Rollout note), replacing MIT's `Copyright <YEAR> <COPYRIGHT HOLDER>`, BSD-3-Clause's `Copyright (c) $YEAR $OWNER, All rights reserved.`, UPL's `Copyright (c) [year] [copyright holders]` and the like.
  - Templates inside an appendix ("How to apply", as in Apache-2.0, EPL and LGPL) are not replaced: they explain how to license new code, not whose code this is.
- For each license text a folder holds:
  - **license on `licenses-copyright.txt`**: a holders block, built from the folder's libraries with that license that have a notice in the map, in the folder's library order, placed as the table below says;
  - **any other license**: the `${COPYRIGHT}` line is removed, together with one blank line right after it.
- The holders block:

  ```
  is-number (pkg:npm/is-number@7.0.0):
    Copyright (c) 2014-present, Jon Schlinkert.
  left-pad (pkg:npm/left-pad@1.3.0):
    No copyright notice in its license files or source code.
  ```

  - The name line is `NoticeLine.nameAndId` followed by `:`, then each holder on its own line indented by two spaces, or the label sentence.
  - Label sentences:
    - `NONE_IN_SOURCES`: `No copyright notice in its license files or source code.`
    - `NO_SOURCES`: `No copyright notice in its license files; its source code is not published.`
    - `UNKNOWN`: `Its package could not be read; no copyright notice was checked.`
  - No library of the folder with that license has a notice in the map (none was looked up, e.g. its only libraries are ours or checksum-only): no block. The `${COPYRIGHT}` line is removed.
- **Where the block goes, by kind of text:**

  | Text | Block |
  |---|---|
  | registry, plain text | replaces the `${COPYRIGHT}` line; none: above the text, then a blank line |
  | registry, HTML (path ends `.html` or `.htm`) | HTML-escaped, in `<pre>…</pre>`, replacing the `${COPYRIGHT}` line; none: right after the `<body…>` opening tag; no `<body>` either: the companion file |
  | downloaded from a URL | the companion file; the download is written as it came |
  | none (no registry entry, or the download failed) | the companion file |

- **The companion file** holds only the block, named like a license text with `copyright.txt` as its location: `<license, '/' → '_'> - copyright.txt`, lower-case (`h2-1.0 - copyright.txt`). It goes through the same `-2` deduplication as the texts. `licenses.xml` doesn't point at it: its `<url>` stays the text's (Decision 17).
- A downloaded text is never filled because it is a third party's page: its markup isn't ours to edit, and it has no `${COPYRIGHT}`.
- `impl/CopyrightPlaceholder` (pure, in `:license-files`): `fill(text, block, html)` and `strip(text)`; `fill` answers null when an HTML text has neither the line nor `<body>`.
- One text per license per folder stays one file. Two licenses that share a file name now compare their filled contents: two different holder lists under one name get `-2`, as two different texts already did.
- Only registry texts are filled or stripped, and only when decoded as UTF-8. Downloaded texts (a PDF, a web page) are written as their bytes.
  - The registry's client hands texts over decoded, so "not valid UTF-8" shows as a replacement character (`U+FFFD`): such a text is written as read, and its block goes to the companion file.
- A text with several `${COPYRIGHT}` lines: the block replaces the first, the others are stripped, so none ships.
- Size: one line or two per library, about 100 bytes each, so a folder with 300 MIT libraries adds about 30 KB to `mit - mit.txt`.

### 17. `licenses.xml` points at the text file in the folder

- `<url>` of a license is the name of the file `LicenseTextFiles` wrote for it in the same folder, after its `-2`/`-3` deduplication (`epl-1.0 - epl-1.0.txt`).
- `LicenseTextFiles.texts` returns the file name per license beside the files, so `LicensesXml` can't compute a name of its own that differs.
- Missing texts:
  - a text at a URL that could not be downloaded keeps its URL, so a reader can still find it;
  - a license with no registry entry has no `<url>`, as before.
- This changes a `licenses.xml` requirement of the license files change: the registry path was the plugin's behaviour, but it pointed at a file that isn't in the zip.

## Out of Scope

- **ClearlyDefined and nearest version:** see the proposal. Each could be added as another step in `NoticeDecider` without reshaping the module: ClearlyDefined as one more pushed input, nearest version as a pass over the decided map.
- **HTTP Range reads:** Decision 6, [TD-008](../../../docs/tech-debt/008-read-jars-by-range.md).
- **Holders entered by hand:** there is nowhere to keep them. A later precompute into the license registry would allow them.
- **The summary and the runner:** unchanged. The license texts and `THIRD-PARTY-NOTICES.txt` are the reviewer's view.

## Risks / Trade-offs

- **Artifactory redirecting downloads** (to cloud storage, say) would fail every read, since redirects aren't followed. Accepted: the token must not follow a redirect, and the parity run (section 12) would show it at once as `UNKNOWN` everywhere. Following redirects without the token is the fix if it happens.

- **First report of a component is slower.** About 7 requests and 450 KB per version in the prototype; with whole jars, more bytes. A typical component (~110 versions) should take 1–2 minutes with 16 reads in flight, a large one (~340) up to ~5. The runner waits 30 minutes. Measured by the parity run (`tasks.md` 12.3): ~1.8 requests and ~870 KB per version, 298 versions in 87 s, so ~30 s for a typical component and under 2 minutes for a large one. Range reads are the fix if needed ([TD-008](../../../docs/tech-debt/008-read-jars-by-range.md)).
- **Whole jars are downloaded.** A shaded jar can be 100 MB and is streamed past only for its license files. Accepted for simplicity; the timeout bounds it, and a timed-out jar is `UNKNOWN`.
- **Over-attribution.** Holders of bundled code may be listed (W3C in Batik, Jaeger in OpenTelemetry samplers). This is legally safe, and was accepted in the prototype's spot check (26 of 30 additions were the library's own).
- **The cache is per pod and lost on restart.** Two pods read the same version twice. Accepted: answers are identical, and the cost is time, not correctness.
- **One license text for all its libraries' holders.** MIT asks for "the above copyright notice and this permission notice" with the software. Listing every holder above one shared permission text, each named with its library, is the common practice and was chosen over one full copy per library for size and readability.
- **`licenses.xml`'s `<url>` changes meaning.** A tool that read it as a registry path breaks. None is known: the runner only zips. It is called out in the proposal as a behaviour change.
- **The two lists live in another repository.** Until they are added, the feature is invisible. That is the intended rollout gate, but a forgotten list looks like "working, no notices". The proposal's rollout note says to add them, after the service is deployed.
- **The license plugins read the same texts.** The Maven plugin downloads a registry text and ships it as it is, so once the registry uses `${COPYRIGHT}` its output shows that line where it showed `Copyright <YEAR> <COPYRIGHT HOLDER>`, and ICU and EDL-1.0 lose their sample holder. Accepted: both are placeholders, neither names the library's holder, and the plugins are being replaced by the service.
- **The statement-count sum in the cross-check** (Decision 3) can double-count a file. It is kept for parity; changing it is a separate decision with its own parity run.
