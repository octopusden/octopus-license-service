## Why

The license policy is global: a license is allowed for every library in every component, or for none. Some decisions are narrower: a license that is not allowed is still acceptable for a named package, sometimes only in named components.

- An image built on an operating-system base image ships that system's own tools, some under GPL. Legal treats them as an aggregate next to our software: the GPL does not extend to it. Today each of them is a `NOT_ALLOWED` violation in every component that uses the base image.
- An image that ships an unmodified AGPL server with our plugin is the same case, for one component only.
- A license allowed for a few components only, the way IBM libraries were, can be expressed only by allowing it everywhere.

Allowing those licenses globally would let any other library under them pass unseen. Overriding the libraries' licenses would write a false license into the license files, which must carry the real one: the license-text and source obligations of these libraries remain.

## What Changes

**Part A: the exceptions, from the license registry**

- A new, optional registry file, `license-exceptions.yml`: a list of rules. Each rule has:
  - `reason`: why the exception holds; required, shown in the report;
  - `licenses`: the licenses it allows, read through `merges.txt` like every other name; required;
  - `packages`: the packages it applies to, each `pkg:{type}/{namespace}/{name}` without a version, or a prefix ending in `*`; required;
  - `components`: the components it applies to; omitted, it applies to every component.
- A missing file means no exceptions. A rule that cannot be read is skipped and named in the policy's problems, as other registry entries are.

**Part B: the verdict**

- A library the policy would judge `NOT_ALLOWED` is `ALLOWED` when a rule matches its component and its package, and names one of its licenses. Its licenses are kept as found or overridden.
- The judgement records the matching rule's reason. Several matching rules: the first in the file wins.
- An exception never applies to `UNKNOWN`, `INTERNAL` or `UNIDENTIFIED` libraries: it allows a known license, it does not name one.

**Part C: the report**

- The summary lists every library allowed by an exception: its id, licenses, reason and the files it was found in. It is counted as `ALLOWED`.
- The license files list it with its real licenses, so a license with no registry text is reported missing, as for any allowed license.
- The licenses that exceptions name count among the licenses the policy needs a text for.

## Affected areas

- `engine/policy-registry`: the exceptions file is read and parsed; `LicensePolicy.judge` takes the component; `Judgement` carries the exception's reason.
- `engine/evaluation`: `LibraryJudge` passes the component; `AssessedLibrary` carries the reason.
- `core` and `server`: `LicenseReportSummary` gains the list of libraries allowed by an exception. Additive: an older client ignores it.
- `runner`: the build log names how many libraries each exception allowed.
- **Behaviour change for callers:** none until the registry holds the file. Then a library that was a `NOT_ALLOWED` violation is `ALLOWED` and listed apart; a build that failed on it passes.

## Out of scope

- The license plugins: they do not read the new file, so the components that still apply them keep today's verdicts.
- The rules themselves: the registry's own change, after this one. Component names are internal and stay out of this repository.
- A version range per package: every version of a matched package is excepted; no decision so far depends on the version.
- Excepting an `rpm`, `deb` or `alpine` package: such packages are skipped before any verdict.
