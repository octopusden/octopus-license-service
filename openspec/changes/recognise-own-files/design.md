## Context

- Builds on `skip-non-library-files` (layers skipped before naming) and `recognise-own-packages` (module ids of the builds read recorded in `LibraryTable`, rule C). Both land first; the spec deltas here restate their text.
- `ChecksumNamer.name(table)`, per checksum-only id: skip when named after an internal group; else `store.bySha256`; a copy in an own repository → `table.recordCopyInOwnRepository(sha256)`; else the first copy with a Maven layout renames it.
- `Ownership.isOurs(id, copyInOwnRepository)` decides a checksum-only id by `isInternalFileName` or the recorded copy. `isOwnRepository(repo) = repo.endsWith("local") && prefixes.any { repo.startsWith(it) }`.
- `JfrogPorts(url, token, xrayPoll)` builds one `ArtifactoryClassicClient`; `ArtifactoryArtifactStore` queries it by AQL.
- The unidentified rows of ours in the run of all external components:

| Seen as | Where its evidence is | Rule |
|---|---|---|
| `portal-core-2.4.0.jar` inside `portal-2.4.0.zip`, module `org.example.portal:portal-core:2.4.0` in the zip's build | the builds read | own artifact, by module |
| `portal-core-2.4.0.jar`, built by another component, stored as `org/example/portal/portal-core/2.4.0/portal-core-2.4.0.pom` | our repository, by name | own artifact, by name search |
| a jar whose sha256 is in `rnd-maven-release-cold-cache` | our repository, a name the prefix rule misses | own repository patterns |
| `processing-client-3.1.0.jar`, released years ago, archived out of the main Artifactory | the cold Artifactory | cold lookup |
| `wallet-app-release.apk`, `classes.jar` in `sample-sdk-4.13.3.aar` | the file itself | apps and SDKs |

## Goals / Non-Goals

**Goals:**
- A checksum-only file of ours is `INTERNAL` whenever a build, a stored copy or its own kind proves it.
- No third-party file becomes ours by a coincidence of names.

**Non-Goals:**
- Ownership of named packages: `recognise-own-packages`.
- Naming a file of ours by a fuzzy match (same name, other version).

## Decisions

### 1. Own repositories are patterns

- `OwnershipRules.ownRepositories: List<String>`, each a whole-name pattern where `*` matches any run of characters and every other character matches itself.
- `isOwnRepository(repo)`: the name matches any pattern.
- Configuration: `license-service.ownership.own-repositories`. The old `own-repository-prefixes` stays readable: each prefix `p` is added as the pattern `p*local`, and, for each start of `local` that `p` ends in, the one name it completes (`rnd-maven-loc` → `rnd-maven-local`, `rnd-maven-local` → itself): the old check let the prefix and the `local` ending overlap by 1 to 5 characters (`OwnershipRules.patternsOfPrefix`). Both lists are joined; at least one entry in all is required.
- Patterns, not a list of names: repository names follow conventions (`rnd-*-local`), and a new repository of the same convention needs no config change.

### 2. Ownership facts of one scan

- `OwnershipFacts` and `Ownership.isOurs(id, facts)` come from `recognise-own-packages` (its Decision 5): `ownChecksums` and `buildModules`.
- This change adds one fact: `aarEntries`, the entries of the released files that are `.aar`, for Decision 6.
- `ownChecksums` gains two sources: a cold copy in one of our repositories (Decision 4) and a name-search hit (Decision 3).

### 3. Named after an artifact of ours

- The stem is the file name without `.jar`. The candidates for `<artifactId>-<version>` are the stem and each prefix of it that ends right before a `-` and itself contains a `-`: `portal-core-2.4.0-plain` gives `portal-core-2.4.0-plain`, `portal-core-2.4.0` and `portal-core`.
- A candidate is proven when it equals `<artifactId>-<version>` of:
  - **a module of the builds read**, whose group is an internal group, once the checksum lookups found no copy. No name search. Done in `ChecksumNamer`, which records the checksum as ours; `Ownership.isOurs` reads only that record, so no step decides by the name without the lookup.
  - else **a stored file** found by one AQL name search: `$or` of `name $match "<candidate>.*"` and `"<candidate>-*"` over all candidates, limited by `repo $match` to the own-repository patterns (a name such as `commons-io-*` is in every remote cache), kept when its path ends in `{artifactId}/{version}` and the group before it is an internal group. Done in `ChecksumNamer`; a hit records the checksum as ours.
- The internal-group condition on the stored copy is what keeps a vendor jar uploaded by hand to our repository out (its path carries the vendor's group).
- `ArtifactStore.byNames(prefixes: List<String>): List<StoredFile>`, memoized per scan like the other queries.
- The version must be part of the match: the stem has to start with `<artifactId>-<version>` and continue with nothing or `-`.

### 4. The cold Artifactory

- A second `ArtifactStore`, optional, from `license-service.cold-artifactory.url` and `.token`. `JfrogPorts` builds its client when the URL is set; `ScanPorts.coldStore: ArtifactStore?`.
- Asked by `bySha256` only, only when the main store returned no copy at all.
- Its copies go through the same steps as the main store's: a Maven layout renames the file, and a Maven id of an internal group is ours by the existing rule; else a copy in an own repository → ours.
- Unreachable → not asked again in the scan, and one `COLD_ARTIFACTORY_UNAVAILABLE` finding. An archive is a best effort: it may only add names, and an outage of it must not fail every report that has a checksum-only file. The files it would have named stay unidentified, which the trust grade counts, and the finding gives `OWNERSHIP_UNCHECKED` (Decision 7).
- Its store fails under its own system name, `cold Artifactory`, so the finding does not read as an outage of the main one. (added on review)
- URL set without a token → the service does not start; token without URL → ignored.

### 5. Order in `ChecksumNamer`

- Per checksum-only id, first match wins: layer (skip) → internal file name (ours) → main `bySha256`, or cold `bySha256` when the main store had no copy (Maven layout: rename; else own repository: ours) → own artifact by module (ours) → name search (ours).
- A copy in a Maven layout names the file before a copy in our repositories can make it ours, whichever repository holds that copy. Our Maven repositories store in that layout too: our files get an id of an internal group, ours by the existing rule, and a vendor jar uploaded to our repository gets its vendor's id instead of passing as ours by where it is stored. A copy in our repositories decides only when no copy names the file: a non-Maven repository, or a path that is not `{artifactId}/{version}`.
- Copies naming the file under an internal group and under another: the other name wins, whatever order Artifactory answers in. A vendor jar re-published under one of our groups must not pass as ours.
- The checksum lookups come before both name matches: a checksum is the stronger evidence, and a third-party file must not be claimed by a name. `junit-4.13-beta-1.jar` starts with `junit-4.13` of a module `org.example:junit:4.13`, yet its copy in a remote cache names it `junit:junit:4.13-beta-1`.
- Any copy outside our repositories, even one whose path names nothing, rules out both name matches: the file stays unidentified. A file that has a copy somewhere outside our repositories is evidence of a third-party file.
- A cold Artifactory that cannot be asked rules out both name matches for every file the main one has no copy of: no lookup proved that no copy exists. Those files stay unidentified and the report carries `COLD_ARTIFACTORY_UNAVAILABLE`; a report made once the cold Artifactory is back recognises them.
- A name search Artifactory cannot answer is treated like the cold Artifactory: not run again in the scan, one `NAME_SEARCH_UNAVAILABLE` finding, and the files it would have proven ours stay unidentified. It only adds evidence, so a slow query must not fail a report that today finishes. The module match needs no lookup and still applies. (added on review)

### 6. Our Android apps and SDKs

- In `Ownership.isOurs`: a checksum-only file named `*.apk` is ours; a file named `classes.jar` is ours when its `foundIn` is not empty and every entry is a released `.aar`.
- An app in our release is ours: third-party apps are not shipped inside our distributions.
- `classes.jar` is the code an `.aar` was compiled from; directly in our released `.aar`, it is that module's code. Inside an `.aar` nested in a zip, the `.aar` may be a dependency, so it is left alone.

### 7. A lookup that could not answer lowers trust

- `COLD_ARTIFACTORY_UNAVAILABLE` and `NAME_SEARCH_UNAVAILABLE` each give the component trust reason `OWNERSHIP_UNCHECKED` (`MEDIUM`), detail `"{subject}: {detail}"`, from `IdentificationRule`. Without it, the files left unidentified lower the grade with no reason naming the outage.
- `MEDIUM`, as `UNIDENTIFIED_BINARIES`: the list is complete, only whose some files are is unchecked. The fix is to run the report again.
- The trust parity check excuses a component with either finding, as it excuses `SBOM_UNREADABLE`: the prototype had neither lookup. (added on review)

## Out of Scope

- A name match without the version: see the proposal.
- Name search in the cold Artifactory: its repositories hold old releases, found by checksum; no rows in the run needed a name search there.

## Risks / Trade-offs

- A too-broad pattern in `own-repositories` makes vendor files stored there by checksum ours. Limited by Decision 5 to copies that name nothing: a vendor jar in a Maven layout is named by its group wherever it is stored. Mitigated further by the config review; patterns stay per convention.
- A candidate split can match a different artifact (`portal-core-2.4.0-1.jar` against the module `portal-core:2.4.0`, read as classifier `1`). Accepted only for a file no Artifactory stores: a third-party file with a copy anywhere is named by it or stays unidentified. The match still needs one of our modules or our stored files of that exact name and version.
- The name search costs one AQL query per checksum-only file still unnamed after the checksum lookups. Bounded by the number of such files (417 distinct in the run), memoized per scan.
- The name search's version-less candidate (`commons-io` from `commons-io-2.11.0.jar`) matches every stored version in our repositories, so one query can answer many rows. Raised on review; kept, since a failure no longer fails the scan (Decision 5). Only a copy whose path is `{artifactId}/{version}` of a candidate counts.
- After the cold Artifactory or the name search fails mid-scan, files handled before the failure were judged with that lookup and later ones without. Raised on review and kept: the earlier files had more evidence, not the same.
- Our own file stored only in a generic repository under a three-part path is named as a Maven library, not ours. Raised on review and kept: the other order would hide a vendor jar's license. Taking the repository type into account: TD-007.
- A dependency `.aar` nested in our released `.aar` makes its `classes.jar` ours: Xray gives no path inside the archive. Raised on review and accepted as rare: TD-006.
- The cold Artifactory's hits cannot be measured offline. Measured by rerunning the components with `own_name` rows (task 6).
