## 1. Rules and matching (Decisions 3, 4)

- [x] 1.1 Write failing unit tests in `LicensePolicyExceptionTest`:
  - [x] 1.1.1 a rule without `components` allows a `NOT_ALLOWED` library in any component, keeping its licenses and carrying the reason
  - [x] 1.1.2 a rule with `components` applies in a listed component only
  - [x] 1.1.3 a `*` pattern matches by prefix: `pkg:golang/github.com/grafana/*` matches `…/grafana/loki/v3`, not `…/grafanax/y`
  - [x] 1.1.4 an exact pattern does not match a longer name; case is compared as written
  - [x] 1.1.5 an empty namespace renders `pkg:{type}/{name}`
  - [x] 1.1.6 a license the rule does not name stays `NOT_ALLOWED`
  - [x] 1.1.7 one of several found licenses named by the rule is enough
  - [x] 1.1.8 a synonym in the rule or in the library matches its canonical name
  - [x] 1.1.9 `UNKNOWN` and already `ALLOWED` libraries carry no reason
  - [x] 1.1.10 an override applies first; the exception sees the overridden licenses
  - [x] 1.1.11 two matching rules: the first written wins
  - [x] 1.1.12 no coordinates: never excepted
  - [x] 1.1.13 a rule with `components` never applies to a library judged without a component (added on review: sources are judged without one)
- [x] 1.2 Implement:
  - [x] 1.2.1 `model/ExceptionRule.kt` — reason, licenses, package patterns, components; `appliesTo(component, coordinates)`
  - [x] 1.2.2 `model/Judgement.kt` — `exception: String?`
  - [x] 1.2.3 `model/LicensePolicy.kt` — `judge(licenses, coordinates, component)`, component optional; rules looked up only on `NOT_ALLOWED`
  - [x] 1.2.4 `LicenseRegistryParser.parse` takes the rules internally until section 2 reads them from the file
- [x] 1.3 Confirm `:license-policy-registry:test` passes. `:license-policy-registry:check` green: 106 tests, 13 in `LicensePolicyExceptionTest`; detekt and ktlint clean.

## 2. Reading the file (Decisions 1, 2)

- [x] 2.1 Write failing unit tests in `ExceptionRulesParserTest`:
  - [x] 2.1.1 the worked example's file reads as two rules, the second with one component
  - [x] 2.1.2 no file: no rules, no problem
  - [x] 2.1.3 a rule without `reason`, `licenses` or `packages`, or with an empty list: skipped, a problem names its position
  - [x] 2.1.4 a package with a version, without `pkg:{type}/`, or with `*` before the end: rule skipped, a problem names the package
  - [x] 2.1.5 a map instead of a list, and invalid YAML: no rules, one problem
  - [x] 2.1.6 a byte order mark at the start reads as without
  - [x] 2.1.7 a rule with a field no rule has (`component` for `components`) is skipped (added on review: a misspelt `components` would otherwise allow the license in every component)
  - [x] 2.1.8 an empty file: no rule, no problem (added on review)
  - [x] 2.1.9 a scoped npm package (`pkg:npm/@angular/core`, `pkg:npm/@angular/*`) is read and matches; one with a version after the scope is still refused (added on review: the `@` of an npm scope skipped the rule)
- [x] 2.2 Implement:
  - [x] 2.2.1 `impl/parser/ExceptionRules.kt` — parse the YAML into rules and problems
  - [x] 2.2.2 `LicenseRegistryParser` passes the file's rules to the policy
  - [x] 2.2.3 `BitbucketLicensePolicySource.ROOT_FILES` gains `license-exceptions.yml`; `BitbucketLicensePolicySourceTest` covers it
  - [x] 2.2.4 `engine/policy-registry/build.gradle.kts` — Jackson YAML from the Jackson BOM at `jackson.version`
  - [x] 2.2.5 the internal `parse` taking rules from section 1 is gone; `LicensePolicyExceptionTest` writes its rules as YAML (added on review)
- [x] 2.3 Confirm `:license-policy-registry:test` passes. `:license-policy-registry:check` green: 127 tests, 20 in `ExceptionRulesParserTest`, 11 in `BitbucketLicensePolicySourceTest` (its new test failed without the `ROOT_FILES` entry); detekt and ktlint clean.

## 3. Texts for exception licenses (Decision 6)

- [x] 3.1 Write a failing test in `LicensePolicyTextTest`: an exception license without a text is in `licensesWithoutText`, once, sorted with the whitelist's.
- [x] 3.2 Implement in `LicensePolicy.licensesWithoutText`.
- [x] 3.3 Confirm `:license-policy-registry:test` passes. The new test failed first; `:license-policy-registry:check` green with 128 tests.

## 4. Judging in the component

- [x] 4.1 Write failing tests in `LibraryJudgeTest` and `LicenseEvaluatorTest`:
  - [x] 4.1.1 the inventory's component reaches the policy
  - [x] 4.1.2 an excepted library is `ALLOWED` and carries the reason
  - [x] 4.1.3 a library marked ours that matches an exception is `INTERNAL`
- [x] 4.2 Implement:
  - [x] 4.2.1 `LibraryJudge` takes the component and passes it
  - [x] 4.2.2 `AssessedLibrary.exception: String?`
  - [x] 4.2.3 the parity view in `testFixtures` keeps comparing without the new field: it maps fields by name, so it needed no change
  - [x] 4.2.4 each source is judged with the coordinates and component, so a disagreement sees the exceptions; `LibraryJudgeTest` covers an excepted license against a not-allowed one (added on review: judged without them, two non-allowed sources never disagreed, though the library was allowed by one of them)
- [x] 4.3 Confirm `:license-evaluation:test` passes. The tests failed to compile first; `:license-evaluation:check` green with 87 tests; every module's tests and the parity source set compile.

## 5. Summary and runner (Decision 5)

- [x] 5.1 Write failing tests:
  - [x] 5.1.1 `SummaryMapperTest`: an excepted library is in `exceptions` with id, licenses, reason and sorted files, counted `ALLOWED`, not a violation
  - [x] 5.1.2 `SummaryMapperTest`: no exception gives an empty list
  - [x] 5.1.3 `BuildLogTest`: one line per reason with its count; the outcome is unchanged
  - [x] 5.1.4 the client reads a summary without `exceptions` as an empty list
  - [x] 5.1.5 `BuildOutcomeTest`: excepted libraries never fail a build, every flag set, in both modes (added on review: the outcome is decided in `BuildOutcome`, not `BuildLog`)
- [x] 5.2 Implement:
  - [x] 5.2.1 `ExceptedLibrary` next to the other summary types in `core/dto/LicenseReportSummary.kt`, and `LicenseReportSummary.exceptions`, defaulting to empty. Named `ExceptedLibrary`, not `LicenseException`: the latter reads as a throwable
  - [x] 5.2.2 `SummaryMapper` fills it
  - [x] 5.2.3 `runner/BuildLog` logs it; one library reads `1 library` (added on review)
- [x] 5.3 Confirm `:server:test`, `:runner:test` and `:client:test` pass. The tests failed to compile first; then server 133, runner 89, client 10 green; `./gradlew build` green, 984 tests, none skipped.

## 6. Finalization

- [x] 6.1 `./gradlew build` green, detekt and ktlint clean: 984 tests, none skipped.
- [x] 6.2 No component name of ours in this repository: examples use `dashboard-plugin`, `solution-a`, `other-service`, `sample-portal`; a grep of the changed files for our component names and ticket keys finds none.
- [x] 6.3 Out of scope holds: no plugin file changed; a rule has no version field and a package with a version is refused; `PackageScope` is unchanged, so `rpm`/`deb`/`alpine` are still skipped before any verdict.
- [x] 6.4 The risks in `design.md` are still accurate: broad prefixes, renamed components and the missing version range all behave as described.
