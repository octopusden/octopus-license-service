## Why

Only a Maven package can be ours today: its group starts with an internal group. Every other package type is third-party, whatever it is. Our own Go modules, our iOS SDK consumed as a pod, our Helm chart, and Maven modules built under Gradle's default group all reach the license check as outside libraries with no license.

In a run over every external component, 26 of the 331 libraries with no known license were our own code, in 32 components. Each one is an `UNKNOWN` violation that no license decision can fix, and it keeps those components out of a build that fails on violations.

## What Changes

A package is ours when any of these holds; everything that is ours today stays ours.

- **Internal names per package type.** A new setting, `license-service.ownership.internal-names`, maps a package type (`golang`, `cocoapods`, `helm`, `npm`…) to name prefixes. A package of that type whose name starts with one, up to a boundary, is ours. `internal-groups` stays the Maven list, unchanged.
- **Go modules built from local source.** A Go module whose path is relative (`./…`, `../…`) or whose first path element has no dot is ours. Go downloads a module only by a path that starts with a host name, so such a module was built from source next to the build: a sibling folder through `replace`, a module without a host, or the binary's own main package (`command-line-arguments`). Go's standard library (`std`, `stdlib`) is the exception.
- **Gradle's default group of the same build.** A Maven package whose group has no dot and equals the group or the artifact of a module of a build read for the same component version, at that module's version, is ours. Gradle gives a subproject without a group the root project's name as its group (`nfc_card:hexec` next to the module `nfc_card:sdk`; `simicx-tests:message-defs` next to the module `org.example:simicx-tests`).
- **Where a package is stored never makes it ours.** Our local repositories also hold vendor libraries uploaded by hand, which would silently skip the license check. Being stored in one of our repositories stays evidence for checksum-only files only, as today.

## Affected areas

- `engine/inventory`: `Ownership`, `OwnershipRules`, `LibraryTable` (records the default groups of the builds read), `FileContentReader` (passes each build it reads).
- `server`: `OwnershipProperties` gains `internalNames`; `LicenseServiceConfig` passes it on.
- Behavior change for consumers: a library that becomes ours gets verdict `INTERNAL` and leaves the counts, the violations and the license files. Reports for the same version can show fewer `UNKNOWN` libraries than before.
- Spring Cloud Config `license-service.yml`: the internal names, and any further Maven group of ours added to `internal-groups`, are configuration, not code.

## Out of scope

- Ownership of checksum-only files: unchanged.
- Which archives of ours are followed into their build (`isOwnArchive`): still Maven internal groups only; a nested archive is always a Maven dependency.
- Renaming modules at their source, such as a Go module named after a GitHub path it does not live at: the owning team's choice; `internal-names` can list the exact path meanwhile.

## Rollout note

- With `internal-names` unset, rules A and the Maven list behave as today; rules B and C need no setting and apply at once.
- Measured on the run of all external components: rules A, B and C cover 122 of the 123 unknown rows of ours. The last one is a Maven group of ours outside the configured internal groups (a shorter company prefix); adding that group to `internal-groups` covers it, with no code change.
- A wrong prefix hides a third-party library from the license check. Prefixes are listed by hand and reviewed in the config repository; keep them as long as possible (a full module path rather than a host when only one module is meant).
