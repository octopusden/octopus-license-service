## Context

- `LicenseRegistryParser.overrides` splits each key of `thirdparty-licenses.properties` on `--` and keeps it only with three parts; anything else is a problem line.
- `OverrideRule(key, groupId, artifactId, versions, licenses).matches(MavenCoordinates, numericVersion)`: group and artifact equal, version `Exact` as written or `InRange` by `versions-api`.
- `LicensePolicy.judge(licenses, coordinates: MavenCoordinates? = null)`: the greatest matching key wins.
- `LibraryJudge.coordinates(id)` gives Maven coordinates for a Maven purl, else null. `MavenCoordinates` of the policy is used by `LibraryJudge` and policy tests only.
- `PackageId.Purl(type, name, version)` keeps the namespace inside `name` (`github.com/pkg/browser`); `PackageId.Unrecognized(raw)` keeps `cpp://apache:http_server:2.4.71` verbatim, type `cpp`.

## Goals / Non-Goals

**Goals:**
- One registry file overrides a library of any package type, with the matching rules Maven overrides already have.
- Maven keys and their behavior unchanged, in the service and in the license plugins.

**Non-Goals:**
- Overriding by file name or checksum.
- Version ranges for version schemes `versions-api` cannot read: such a library matches exact versions only.

## Decisions

### 1. `PackageCoordinates` replaces the policy's `MavenCoordinates`

- `PackageCoordinates(type, namespace, name, version)`; a Maven library is `type = maven`, `namespace = group`, `name = artifact`.
- `LicensePolicy.judge(licenses, coordinates: PackageCoordinates? = null)`; `OverrideRule` holds `type`, `namespace`, `name` and matches on all three plus the version.
- Replaced, not added beside: the policy's `MavenCoordinates` has no user outside `LibraryJudge`, and two coordinate types would need two match paths. The inventory's own `MavenCoordinates` is untouched.

### 2. Keys of three or four parts

- Three parts: `group--artifact--version`, type `maven`, as today.
- Four parts: `type--namespace--name--version`. The namespace may be empty (`npm----left-pad--1.3.0`) for a package without one.
- A four-part key of type `maven` is a problem line: written that way the license plugins would skip it, so the service and the plugins would disagree on the same registry.
- Any other count of parts, an empty type, name or version, and an unreadable range remain problem lines, named in the problem text.

### 3. Splitting a library into coordinates

- In `LibraryJudge`, from the inventory's id:
  - `Purl`: namespace is `name` up to its last `/` (empty without one), name after it; version is the purl's version up to a `?` or `#`, so qualifiers never stop an exact match.
  - `Unrecognized` of the form `type://namespace:name:version`: namespace up to the first `:`, version after the last, name between. Xray writes C/C++ libraries this way, and other types as `type://name:version`, which gives an empty namespace. A name holding `:` stays whole. (changed on review from exactly three parts, which left those ids without an override and without a warning)
  - Anything else, checksum-only ids included: no coordinates, so no override.
- Parts are compared as written in the id: a purl's percent-encoding (`%40scope`) is part of the namespace, and the key has to spell it the same.

### 4. The same version matching

- `OverrideVersions` is unchanged: exact as written, range through `versions-api`, the range only for a version it can read.
- The license plugins' tie-break (the greatest key) applies across both key forms; keys of different types never match the same library, so the forms never compete.

## Out of Scope

- The 13 C/C++ overrides: a registry change after this lands.
- The license plugins' reading of four-part keys: the Maven plugin skips them with a warning; the Gradle plugin is checked before the first one lands (task 4).

## Risks / Trade-offs

- A Go version like `v1.2.3` may not be read by `versions-api`, so a range override never matches it. Accepted: exact versions work, and a range for non-Maven schemes waits for a case.
- A key's namespace spelled differently from the id (`%40scope` vs `@scope`) silently does not match. Mitigated by the scenario in the spec and by naming the example form in the registry's README.
- A registry with a four-part key read by a plugin that fails on it would break builds. Mitigated by task 4 before any such key is added.
