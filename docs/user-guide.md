# Third-party licenses: user guide

## TL;DR

The license service lists the third-party libraries in every component version you ship, judges each library's license against the license registry, and writes the license files for the delivery. A step in the TeamCity Build, RC, Release Checklist and Release templates runs it, so you don't set anything up. Build runs a quick check that warns; RC and later produce the license files and can fail the build. When a build fails, the log line tells you which library and why, and [When the check fails](#when-the-check-fails) says what to do.

- [Where the check runs](#where-the-check-runs): the four stages and the flags that fail a build
- [How the license list is built](#how-the-license-list-is-built): sources, verdicts and trust levels
- [Reading the result](#reading-the-result): the build log, the artifacts, DMS
- [When the check fails](#when-the-check-fails): each failure and its fix
- [What is skipped](#what-is-skipped): components the service leaves out
- [Known gaps](#known-gaps)

## Where the check runs

| Stage | What runs | Can it fail the build? |
| --- | --- | --- |
| Build | A quick check of what Xray knows right now. No wait for Xray and no license files. | Only on a library Xray has already scanned and found not allowed. Never because the service is unavailable or the file isn't indexed yet. |
| RC | The full report: waits for Xray, then produces the license files. | Yes, on a violation the step is set to fail on, and when there is no answer to check. |
| Release Checklist | The full report, as for RC. | Yes, as for RC. |
| Release | The full report, as for RC. | Yes, as for RC. |

Every stage prints the result in the build log. RC, Release Checklist and Release also keep the report and the license files as build artifacts.

A build fails only on the problems its step asks for, through these runner flags:

| Flag | Fails on |
| --- | --- |
| `--fail-on-not-allowed` | a library whose license the license registry does not allow |
| `--fail-on-unknown` | a library with no known license |
| `--fail-on-unidentified` | a file nobody could name as a library |
| `--fail-on-disagreement` | a library whose license sources would give different verdicts |

A missing license text is printed as a warning and never fails the build.

## How the license list is built

1. What the version releases: The service asks the components registry which files a component version releases: the files its TeamCity build publishes (`{name}_ee`, `{name}_ie`, `{name}_ee_docker`), or the Maven coordinates and docker images registered for it.
2. What is inside each file: JFrog Xray lists the libraries in each released file. The build's own dependency list, and an SBOM (CycloneDX) if the build publishes one, add what Xray can't see.
3. Which libraries count: Our own libraries, image layers, OS packages and base-image Python are left out. What remains is third-party.
4. The verdict on each library: The license registry decides whether each license is allowed. It also holds overrides, which name the license of a library its sources get wrong, and exceptions, which allow a not-allowed license for a named library or component.
5. How complete the list is: The trust level says how far the list can be trusted (see below).
6. The license files: For each released file, the service writes `THIRD-PARTY.txt`, `licenses.xml`, the license texts with the copyright holders, and `THIRD-PARTY-NOTICES.txt`, in the same format as the old license Maven and Gradle plugins.

### Verdicts

| Verdict | Meaning |
| --- | --- |
| `ALLOWED` | The license registry allows the license, or an exception allows it. |
| `NOT_ALLOWED` | The license registry does not allow the license. |
| `UNKNOWN` | No source knows the library's license. |
| `UNIDENTIFIED` | A file was found, but nobody could name the library it is. |

### Trust levels

The trust level says whether the library list is complete. It never fails a build by itself.

| Level | Meaning |
| --- | --- |
| `HIGH` | The list is complete as far as the sources can tell. |
| `MEDIUM` | The list is there, but part of it is a guess: many unknown licenses, files recognised only by checksum, or no build record. |
| `LOW` | Part of what ships could not be listed, such as compiled-in C/C++ libraries, iOS or Dart code, or a file Xray hasn't indexed. |
| `NONE` | No released file could be read, so there is nothing to judge. |

Each level below `HIGH` comes with reasons, and each reason says how to fix it. The most common ones:

| Reason | What it means | Fix |
| --- | --- | --- |
| Nothing found to check | No build named after the component for this version, and no registered Maven coordinates or docker image | Name the build after the component, or register the released artifacts in the components registry |
| Registered file doesn't exist | The registry names a file Artifactory doesn't have for this version | Correct the coordinates in the components registry |
| File can't be checked | Xray can't look inside the file (`.wim`, ansible `.tar.gz`, `.pom`) | Publish an SBOM for it, or check it by hand |
| Nothing found inside | No outside libraries found; for C/C++ this usually means they are compiled in | Publish an SBOM from the build, or confirm it uses no outside code |
| Expected libraries are missing | The registry says the component contains a language, but no library of that kind was found | Publish an SBOM for that part, or correct the registry label |
| Full library list not available | Dart, iOS or compiled C/C++ code that our sources can't list completely | Publish an SBOM from the build |
| Only the build's list used | Xray hasn't indexed the file yet | Add the repository to Xray's indexed resources, or reindex the file |
| Licenses unknown | Xray has no license for 10% or more of the libraries | Add licenses through registry overrides, or publish an SBOM that carries them |
| Some files couldn't be identified | 10% or more of the outside files were recognised only by checksum | Review those files and add registry overrides for the ones that matter |
| No build record | Xray scanned the file, but no build was found for it | Publish build-info for the build, or set its `build.name` and `build.number` properties |

## Reading the result

### In the build log

The step prints one block per run. A full report looks like this:

```
License report for my-component:1.2.3: DONE
Generated 2026-12-14T08:51:47Z by license service 1.1.0, license registry commit 048c176
Trust: HIGH
Libraries: ALLOWED 212, NOT_ALLOWED 1, UNKNOWN 3
Allowed by exception: 2 libraries, Approved for this component by legal
WARNING: pkg:maven/org.example/lib@1.0 is NOT_ALLOWED (GPL-3.0) in my-component-1.2.3.zip
WARNING: License text of Custom-License missing: no text in the license registry
```

- Lines starting with `WARNING:` are worth reading. In a quick check, a file Xray hasn't indexed yet is not a warning: the full report at RC waits for it.
- Lines starting with `ERROR: License check fails the build:` say why the build failed.
- A violation marked `(preliminary: Xray has not scanned these files yet)` comes from a quick check and never fails a build.

### In the build artifacts

The step writes two files to its output directory, `license-report` by default:

| File | Contents |
| --- | --- |
| `license-report.json` | The whole report: status, trust level and reasons, library counts, every library that isn't allowed with its licenses and files, missing license texts, and sources that disagree |
| `<component>-<version>-licenses.zip` | The license files, full report only (see below) |

Inside the zip, each released file that was read has its own folder with `THIRD-PARTY.txt`, `licenses.xml`, the license texts and `THIRD-PARTY-NOTICES.txt`. A `NOT-CHECKED.txt` at the top lists any released file that could not be read, and why, so "not checked" is never confused with "nothing found".

### In DMS and the Delivery Portal

The license files will be published to DMS as a new Licenses distribution of the component version, one file per released file, and the Delivery Portal will include them in the delivered distribution. This is being set up and is not live yet.

## When the check fails

| What you see | What it means | What to do |
| --- | --- | --- |
| `... is NOT_ALLOWED (...)` | A library's license is not allowed | Replace the library, or ask for an exception in the license registry if its use is acceptable |
| `... is UNKNOWN ()` | No source knows the license | Add the license through an override in the license registry, or publish an SBOM that carries it |
| `... is UNIDENTIFIED` | A file nobody could name | Check what the file is; if it's ours, publish it to our Artifactory; otherwise add an override for it |
| `... but its sources disagree: ...` | Two sources give licenses with different verdicts | Add an override that names the right license |
| `no released file could be read (trust NONE)` | Nothing was checked | Fix the trust reason printed above it, usually the build name or the registered coordinates |
| `License service unavailable for ...` | The service could not be reached, was busy, or the report timed out | Rerun the build. At Build this never fails; at RC and later it fails, so nothing ships unchecked |
| `License report for ... FAILED: ...` | Artifactory or Xray could not be read | Rerun the build; if it keeps failing, ask the service owners |
| `License runner did not run: ...` | The step's arguments could not be read | Fix the step's settings. At RC and later this fails the build |

## What is skipped

Some components are out of scope. For them the step prints `License report for <component>:<version> skipped: <reason>`, and the build passes even with a `--fail-on-*` flag. The first rule that matches wins:

| Reason printed | When |
| --- | --- |
| `Archived component` | The component is archived in the components registry |
| `Internal component: its distribution is not external` | The component isn't delivered to customers |
| `Built with WHISKEY` | The component's build system is WHISKEY |
| `Test component` | The components registry marks it as a test component |
| `Documentation component` | The component id starts with `doc_` or `doc-` |
| A reason from the service's configuration | The component is listed in the service's configured exclusions, such as document formats that ship no code |

## Known gaps

- C/C++, iOS and Dart code is mostly invisible to Xray. Without an SBOM from the build the list stays incomplete, and the trust level says so.
- The quick check at Build only sees what Xray has indexed at that moment, so most of its findings are preliminary. The full answer comes at RC.
- Missing license texts are reported but never fail a build.
- The service keeps a finished report for about an hour. The copy that lasts is the one in the build artifacts.
- Publishing to DMS and the Delivery Portal is not live yet.
