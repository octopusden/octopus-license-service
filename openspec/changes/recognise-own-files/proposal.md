## Why

A file Xray finds inside a released file but cannot name becomes a checksum-only id, and evaluation turns every checksum-only id that is not ours into an `UNIDENTIFIED` violation. Today a checksum-only file is ours in two cases only: its name starts with an internal group, or a copy with the same sha256 sits in a repository that starts with an own-repository prefix and ends with `local`.

Most unidentified files are our own and fail both checks. In the run over every external component, 304 of the 931 unidentified rows (component × file) were our own code:

- the jar a module builds from its own sources, packed into the zip, war or image it publishes, and never published on its own (68 rows);
- a file stored with the same checksum, but in a repository the rule does not count as ours (19 rows);
- an older version of one of our modules, archived out of the main Artifactory, so the checksum search finds nothing (217 rows);
- our Android apps and the compiled code of our SDKs (34 rows).

Each is a violation no license decision can fix, and together they keep many components out of a build that fails on violations.

## What Changes

A checksum-only file is ours when any of these holds; everything that is ours today stays ours.

- **Own repositories as patterns.** `license-service.ownership.own-repositories` lists repository name patterns, `*` matching any run of characters. A repository is ours when its name matches one. It replaces `own-repository-prefixes` and the hidden "ends with `local`" condition; an old prefix `p` still reads as the pattern `p*local`, and as the one name it completes when it ends in the start of `local` (`rnd-maven-loc` → `rnd-maven-local`), so the current configuration keeps working.
- **Named after an artifact of ours.** A file named `<artifactId>-<version>.jar` or `<artifactId>-<version>-<classifier>.jar` is ours when `<artifactId>-<version>` is:
  - a module of our internal groups in a build read for the same component version, when no Artifactory knows its checksum, or else
  - the start of a file name stored in one of our repositories, at a path under an internal group (one name search per file).
  - The version must match exactly: the name with its version is the evidence, not the name alone.
- **The cold Artifactory.** When the main Artifactory holds no copy of a checksum-only file, the same checksum search runs on a second, cold Artifactory, where old releases are archived. A copy there names the file from its Maven path, as a copy in the main Artifactory does today, and a Maven id of an internal group is ours. Unset, nothing changes.
- **Our Android apps and SDKs.** An `.apk` is ours. A `classes.jar` is ours when every released file it was found in is an `.aar`: it is that library's own compiled code.
- **A name match always needs the version.** A file is never ours because its name matches one of our modules whatever the version: an outside jar can share a name with one of ours (`utils`, `core`), and it would silently skip the license check. Instead, the team that builds such a file keeps its Maven metadata in the jar, so it is recognised by its real name.

## Affected areas

- `engine/inventory`: `Ownership` (patterns, own artifacts, apps), `OwnershipRules`, `ChecksumNamer` (name search, cold lookup), `LibraryTable` (the module ids of the builds read, shared with `recognise-own-packages`), the `ArtifactStore` port and its Artifactory adapter (a name search), `JfrogPorts` (a second store).
- `engine/trust`: new component reason `OWNERSHIP_UNCHECKED` (`MEDIUM`) when the cold Artifactory or the name search could not answer; a new value in the report's reason codes. (added on review)
- `server`: `OwnershipProperties.ownRepositories`, the cold Artifactory's URL and token, `LicenseServiceConfig`.
- Behavior change for consumers: these files become `INTERNAL` and leave the violations, the counts and the license files. Reports for the same version show fewer `UNIDENTIFIED` libraries.
- Spring Cloud Config `license-service.yml`: the own-repository patterns. Vault: the cold Artifactory's token.

## Out of scope

- Files of ours with no trace in any Artifactory and no Maven metadata: their owning builds keep `pom.properties` in the jar instead; no rule in the service can prove them ours.
- A `classes.jar` inside an `.aar` that is itself packed in a zip: the `.aar` may be an outside library, so it stays unidentified.
- Which archives of ours are followed into their build: unchanged.

## Rollout note

- With only `own-repository-prefixes` set, ownership by repository behaves as today; the other three rules apply at once.
- The cold Artifactory is optional: without its URL the service starts and skips the cold lookup.
- Before listing a cold-cache repository as ours, confirm the service's Artifactory token can read it; a repository the token cannot see never matches.
- A pattern listing a whole repository makes every file in it ours, outside files stored there by hand included. Keep patterns to repositories that hold our builds' output.
