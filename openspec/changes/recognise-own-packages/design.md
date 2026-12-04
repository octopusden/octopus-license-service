## Context

- `Ownership.isOurs(id, copyInOwnRepository)` is the one definition of "ours" (evaluate-license-inventory, Decision 2). `LibraryTable.libraries()` asks it for every row; evaluation reads `FoundLibrary.ours` and gives `INTERNAL`.
- Today: a `Purl` is ours only through `mavenCoordinates()`; an `Unrecognized` id only when it renders as a Maven id; a `ChecksumOnly` file by its name or a copy in one of our repositories.
- `FileContentReader.Visit.collect` reads every build of a released file, nested builds included. The modules of those builds are the only evidence of what the same build produced.
- Our own non-Maven packages seen in the run of all external components:

| Seen as | Rule that makes it ours |
|---|---|
| `pkg:golang/git.example.com/system/config-service/core@…` | A, `golang: [git.example.com]` |
| `pkg:golang/../shared-lib@…`, `pkg:golang/shared-lib@…`, `pkg:golang/command-line-arguments@…` | B |
| `pkg:golang/github.com/ex/logview@…` (named after GitHub, not hosted there) | A, the exact path |
| `pkg:cocoapods/AuthenticationSdk@…` | A, `cocoapods: [AuthenticationSdk]` |
| `helm://observability-suite:1.0.280` | A, `helm: [observability-suite]` |
| `pkg:maven/nfc_card/hexec@…` in a build with module `nfc_card:sdk:…` | C |
| `pkg:maven/simicx-tests/message-defs@…` in a build with module `org.example:simicx-tests:…` | C |

## Goals / Non-Goals

**Goals:**
- Our own code of any package type is `INTERNAL`, not an `UNKNOWN` violation.
- Each rule fires only on strong evidence: a wrong "ours" hides a third-party library from the license check, the costly direction.

**Non-Goals:**
- Guessing ownership from where a package is stored (Decision 4).
- Changing which nested archives are followed into their build.

## Decisions

### 1. Rule A: internal names per package type

- `OwnershipRules.internalNames: Map<String, List<String>>`, keyed by package type as `PackageId.type` gives it (`golang`, `cocoapods`, `helm`, `npm`).
- The name compared: a `Purl`'s `name`; an `Unrecognized` id's text between `://` and the last `:` (`helm://observability-suite:1.0.280` → `observability-suite`).
- A purl without a version is valid but parses as `Unrecognized`: its name is the text after the type's `/`, up to any `?`, `#` or `@` past its first character, since an npm scope starts with `@` (`pkg:npm/@ex/ui`). Rules A and B both apply to it. (added on review)
- An SBOM purl loses its subpath as well as its qualifiers before it is decoded: an encoded `@` there (`#src%40main`) would read as the version, for ownership, identity and overrides alike. (added on review)
- Prefix match up to the existing boundary set (`.`, `:`, `/`), so `git.example.com` matches `git.example.com/system/x` and not `git.example.community/x`.
- `maven` is not a key: `internalGroups` stays the one Maven list, also used to follow nested archives and to recognise checksum-only file names. A `maven` key in `internal-names` fails startup rather than being half-applied.

### 2. Rule B: Go modules without a host

- A `golang` package is ours when its name starts with `./` or `../`, or its first path element (before the first `/`) contains no `.`.
- Exception: `std` and `stdlib`, which some SBOM generators list for Go's standard library.
- Why it is safe: the Go toolchain resolves a module from a proxy or VCS only by a path whose first element is a host name; anything else came from the build's own source tree.
- Consequence: local packages of a third-party source tree built in one of our builds (Grafana's `pkg/promlib` in a Grafana-based plugin) become ours. The third-party module itself (`github.com/grafana/grafana`) still carries a host and stays third-party, so its license is still judged.

### 3. Rule C: Gradle's default group of the same build

- `LibraryTable.recordBuildModules(build)`, called from `Visit.collect` for every build read, records each module id `g:a:v` as it is.
- A Maven package whose group has no `.` and equals the `g` or the `a` of a recorded module id, and whose version equals that module's version, is ours. Whole ids are kept, not only the dotless parts, so `recognise-own-files` can match a file name against them.
- Per scan, not per file: one component version is one source of truth for what its builds produced.
- The dotless condition is what keeps it safe: real third-party Maven groups without a dot exist (`xerces`, `msv`, `activemq`), and they become ours only if one of our own builds also has a module named exactly that, at the same version. The version is the second guard: subprojects of one build share it, a third-party library almost never does.
- An exact match on module ids was considered; it covers none of the observed cases, as the dependency is a sibling subproject, not the module itself.

### 4. Where a named package is stored never makes it ours

- Our `*-local` repositories hold vendor jars uploaded by hand (an HSM provider, a commercial UI toolkit). Extending the checksum-only rule would make them ours and drop them from the license check.
- Rule A covers the Helm chart and the pod that this rule would have found.

### 5. Where the rules live

- All three in `Ownership.isOurs`. One definition stays in one module.
- `isOurs(id, facts: OwnershipFacts)`: what one scan has learned, as one value. It replaces the `copyInOwnRepository` lambda.
  - `ownChecksums: Set<String>`: the sha256 of checksum-only files proven ours, so far by a copy in one of our repositories (`LibraryTable.recordOwnChecksum`, renamed from `recordCopyInOwnRepository`).
  - `buildModules: Set<String>`: the module ids `g:a:v` of the builds read (Decision 3).
- `LibraryTable.libraries()` builds the facts once and passes them for every row.
- One parameter, not one per rule: the call site stays stable as later rules add facts.
- `OwnershipProperties.internalNames` in the server; `OwnershipConfig` validates that `maven` is not a key and passes the map to `OwnershipRules`.

## Out of Scope

- Checksum-only files and nested-archive following: unchanged rules, see the proposal.

## Risks / Trade-offs

- A too-short prefix in `internal-names` hides third-party libraries. Mitigated by review of the config repository and by keeping prefixes specific; not checked by the service.
- Rule B makes a third-party tree's local packages ours when one of our builds compiles it from source. Accepted: the tree's own module keeps its host and is judged.
- Departs from the prototype's `is_internal` (parity baseline, TD-002). Measured by rerunning the components affected in the run of all external components and diffing their summaries: only `UNKNOWN` libraries of ours may move to `INTERNAL`.
