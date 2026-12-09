## Context

- `LicensePolicy.judge(licenses, coordinates)`: an override replaces the licenses, names become canonical, then `UNKNOWN`, `ALLOWED` if any name is allowed or hidden, else `NOT_ALLOWED`. It knows no component.
- `LicenseRegistryParser.parse(files, commit)` reads the registry's root files that `BitbucketLicensePolicySource.ROOT_FILES` lists; an unreadable entry becomes a problem and is skipped.
- `LibraryJudge` builds `PackageCoordinates(type, namespace, name, version)` from any package id and asks the policy. `LicenseEvaluator.evaluate(inventory, policy)` has the component in `inventory.componentVersion.component`.
- `SummaryMapper` counts `ALLOWED` libraries and lists only the others as violations, so an allowed library leaves no trace in the summary today.

## Worked example

`license-exceptions.yml`:

```yaml
- reason: Tools of the operating-system base image, shipped unmodified next to our software (aggregate)
  licenses: [GPL-2.0, GPL-2.0-or-later, GPL-3.0]
  packages: [pkg:pypi/subscription-manager, pkg:pypi/libcomps]
- reason: Unmodified AGPL server shipped next to our plugin (aggregate)
  licenses: [AGPL-3.0, AGPL-3.0-or-later]
  packages: ["pkg:golang/github.com/grafana/*"]
  components: [dashboard-plugin]
```

| Component | Library | Found with | Verdict |
|---|---|---|---|
| `solution-a` | `pkg:pypi/subscription-manager@1.29.40` | GPL-2.0, GPL-3.0 | `ALLOWED`, first rule |
| `dashboard-plugin` | `pkg:golang/github.com/grafana/loki/v3@v3.5.0` | AGPL-3.0 | `ALLOWED`, second rule: `pkg:golang/github.com/grafana/loki/v3` starts with the prefix |
| `other-service` | `pkg:golang/github.com/grafana/loki/v3@v3.5.0` | AGPL-3.0 | `NOT_ALLOWED`: the second rule names other components |
| `solution-a` | `pkg:pypi/other-tool@2.0` | GPL-3.0 | `NOT_ALLOWED`: no rule names the package |
| `solution-a` | `pkg:pypi/libcomps@0.1.20` | none | `UNKNOWN`: an exception allows a known license only |

## Goals / Non-Goals

**Goals:**
- A license decision narrower than the global lists, scoped to packages and optionally to components, kept in the license registry.
- The report shows every library allowed this way, and why.
- The license files keep the real licenses.

**Non-Goals:**
- Excepting a whole component: the configuration's exclusion list does that.
- Reading the file in the license plugins.

## Decisions

### 1. A YAML file in the license registry

- The decision is license policy, so it lives with the rest of it and is read at the same commit.
- YAML, not a line format: a rule has four fields, two of them lists, and a free-text reason; a line format would need its own escaping.
- Read with Jackson's YAML module, from the Jackson BOM the other modules already use; `engine/policy-registry` gains that one dependency.
- Added to `BitbucketLicensePolicySource.ROOT_FILES`. Absent, the policy has no exceptions and no problem is recorded: older registry commits and the plugins' registries stay valid.

### 2. One unreadable rule is skipped, not the file

- A rule without `reason`, `licenses` or `packages`, with an empty list, a package that is not `pkg:{type}/…`, or a `*` anywhere but at the end: skipped, named in `problems` with its position in the file.
- A file that is not a YAML list: every rule skipped, one problem.
- The rest of the policy holds, as for any registry entry (load-license-policy D4).

### 3. A package is matched by its purl without the version

- `LibraryJudge` already gives coordinates for every library that can carry an override. The policy renders them `pkg:{type}/{namespace}/{name}`, or `pkg:{type}/{name}` with an empty namespace, and compares that with each pattern.
- A pattern ending in `*` matches by prefix; any other pattern matches exactly. Compared as written, case included.
- Xray's C/C++ ids render the same way, so one notation covers every type.
- A library without coordinates (checksum-only ids) is never excepted.

### 4. The exception applies after the verdict, to `NOT_ALLOWED` only

- `judge(licenses, coordinates, component)` computes the verdict as today. Only when it is `NOT_ALLOWED` does it look for a rule.
- A rule matches when `components` is absent or holds the component, a package pattern matches, and one of the library's canonical names is among the rule's canonical licenses.
- One name is enough: the names of a library are alternatives, as for the allowed list.
- The first matching rule in file order wins; its reason goes into `Judgement.exception`.
- An override applies before, so an exception sees the overridden licenses.
- Each source of a library is judged with the same coordinates and component, so a source naming only an excepted license is allowed too, and one excepted license against a not-allowed one is a disagreement.

### 5. Shown in the summary, counted as allowed

- `LicenseReportSummary.exceptions`: a list of `ExceptedLibrary` (`library`, `licenses`, `reason`, `files`), named as `Violation` names its fields. Sorted by library id.
- Counted in `libraryCounts[ALLOWED]`: no new verdict, so callers that decide on verdicts need no change.
- The runner logs one line per reason, with the number of libraries it allowed.

### 6. Exception licenses need a text

- `licensesWithoutText` covers the whitelist and every license an exception names, canonical and sorted. The license files will list them, so a missing text is known at load, not first at a report.

## Out of Scope

- Overrides in source disagreements: a library an override applied to is still never checked for one.

## Risks / Trade-offs

- A broad prefix (`pkg:golang/*`) with no `components` excepts much more than meant. Mitigated by the report listing every excepted library, and by review of registry changes.
- A component renamed in the components registry loses its exceptions silently. Accepted: the library shows up as a violation again, which is visible.
- No version range: a later version of an excepted package under a different license is still excepted when that license is among the rule's. Accepted until a decision depends on the version.
