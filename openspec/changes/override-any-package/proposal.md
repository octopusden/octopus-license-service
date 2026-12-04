## Why

An override in the license registry's `thirdparty-licenses.properties` gives a library its licenses when no source knows them. Today it applies to Maven libraries only: the key is `group--artifact--version`, and the policy is asked with Maven coordinates or nothing.

So a library of any other package type cannot be fixed in the registry. In the run over every external component, 13 well-known C/C++ libraries in 4 components have no license from any source (the SBOM names them without one, and Xray has no license data for C/C++), and the only fix left is a change in each of their builds.

## What Changes

- **A key for any package.** A key with four parts, `type--namespace--name--version`, overrides a library of that package type; a key with three parts stays the Maven key, unchanged. Examples:
  - `cpp--apache--http_server--[2.4,3)` for `cpp://apache:http_server:2.4.71`;
  - `golang--github.com/pkg--browser--v0.0.0-20240102092130-5ac0b6a4141c` for `pkg:golang/github.com/pkg/browser@v0.0.0-20240102092130-5ac0b6a4141c`.
- **The same matching.** A version is compared as written, a range is read as for Maven, and among several matching keys the greatest wins, as today.
- **How a library splits.** A purl's name splits at its last `/` into namespace and name, the version is after `@`. An id `type://namespace:name:version` (Xray's form for C/C++) splits at its `:`. A library that splits into neither is never overridden.
- `--` cannot appear in a key part, as today; `:` is avoided because `.properties` reads it as the end of the key.

## Affected areas

- `engine/policy-registry`: `OverrideRule` matches a package's coordinates, `LicenseRegistryParser` reads four-part keys, `LicensePolicy.judge` takes the coordinates of any package.
- `engine/evaluation`: `LibraryJudge` passes coordinates for every library, not only Maven ones.
- Behavior change for consumers: none until the registry holds a four-part key. Then such a library carries the override's licenses and `overridden`, as an overridden Maven library does.
- The license Maven plugin logs a warning for a key that is not `group--artifact--version` and skips it, so one registry can serve both. The Gradle plugin's handling is to be checked before the first four-part key lands.

## Out of scope

- The overrides themselves (the 13 C/C++ libraries): a registry change, after this one.
- Overriding a checksum-only file by its name: it has no package type or version to match safely.
