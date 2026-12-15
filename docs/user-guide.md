# Third-party licenses: user guide

## TL;DR

The license service lists the **third-party libraries in every component version you ship**, judges each library's license against the license registry, and writes the license files for the delivery. A step in the TeamCity **Build, RC, Release Checklist and Release** templates runs it, so **you don't set anything up**. Build runs a quick check; RC and later produce the license files and **fail the build on a license that is not allowed**. When a build fails, the log line tells you which library and why, and [When the check fails](#when-the-check-fails) says what to do.

- [Why it replaces the license plugins](#why-it-replaces-the-license-plugins)
- [Where the check runs](#where-the-check-runs): the four stages and what fails a build
- [How the license list is built](#how-the-license-list-is-built): sources, verdicts and trust levels
- [Reading the result](#reading-the-result): the readable report, the build log, the artifacts, DMS
- [When the check fails](#when-the-check-fails): each failure and its fix
- [What is skipped](#what-is-skipped): components the service leaves out
- [Known gaps](#known-gaps)

## Why it replaces the license plugins

The license Maven and Gradle plugins only covered part of what we ship. The service covers **every component that publishes to Artifactory**, with nothing for you to configure.

| | License Maven and Gradle plugins | License service |
| --- | --- | --- |
| Adoption | Few components use them | Runs for every external component through the TeamCity templates |
| Setup | Each component owner has to add and configure the plugin | Nothing to set up |
| Build systems | Maven and Gradle only | Anything published to Artifactory: Maven, Gradle, docker images, npm, Go and more |

The plugins will be removed from the components that still use them in a separate change soon. **WHISKEY components keep the plugins**, because the service skips them (see [What is skipped](#what-is-skipped)).

## Where the check runs

| Stage | What runs | Can it fail the build? |
| --- | --- | --- |
| Build | A quick check of what Xray knows right now. No wait for Xray and no license files. | Only on a library Xray has already scanned and found **not allowed**. Never because the service is unavailable or the file isn't indexed yet. |
| RC | The full report: waits for Xray, then produces the license files. | **Yes**, on a library that is **not allowed**, and when nothing could be checked. |
| Release Checklist | The full report, as for RC. | **Yes**, as for RC. |
| Release | The full report, as for RC. | **Yes**, as for RC. |

Every stage prints the result in the build log. RC, Release Checklist and Release also keep the report and the license files as build artifacts.

A missing license text is printed as a warning and never fails the build.

## How the license list is built

**You build, you publish to Artifactory, and the service reads what you published.** It never looks at your source code or your build machine.

- **Which files:** the files your TeamCity build publishes to Artifactory for that version, or the Maven coordinates and docker images registered for the component in the components registry.
- **Which libraries and licenses:** JFrog **Xray** scans each file. The **build info** of your build, and an **SBOM** if your build generates one, add the libraries Xray can't see.
- **When that isn't enough:** the **license registry** overrides a wrong or missing license, and its exceptions allow a not-allowed license for a named library or component.

Our own libraries, image layers and OS packages are left out. For each published file, the service then writes the license files: `THIRD-PARTY.txt`, `licenses.xml`, the license texts with the copyright holders, and `THIRD-PARTY-NOTICES.txt`, in the same format as the license plugins.

### Verdicts

| Verdict | Meaning |
| --- | --- |
| `ALLOWED` | The license registry allows the license, or an exception allows it. |
| `NOT_ALLOWED` | The license registry does not allow the license. **This fails RC and Release.** |
| `UNKNOWN` | No source knows the library's license. |
| `UNIDENTIFIED` | A file was found, but nobody could name the library it is. |

### Trust levels

The trust level says **whether the library list is complete**. It never fails a build by itself.

| Level | Meaning |
| --- | --- |
| `HIGH` | The list is complete as far as the sources can tell. |
| `MEDIUM` | The list is there, but part of it is a guess: many unknown licenses, files recognised only by checksum, or no build record. |
| `LOW` | Part of what ships could not be listed, such as compiled-in C/C++ libraries, mobile app code, or a file Xray hasn't indexed. |
| `NONE` | **No published file could be read, so nothing was checked.** |

Each level below `HIGH` comes with reasons, and each reason says how to fix it. The most common ones:

| Reason | What it means | Fix |
| --- | --- | --- |
| Nothing found to check | No build that follows the standard naming for this version, and no registered Maven coordinates or docker image | **Make sure your build follows the standard**, or register the published artifacts in the components registry |
| Registered file doesn't exist | The registry names a file Artifactory doesn't have for this version | Correct the coordinates in the components registry. Artifacts published only somewhere else, such as an external disk, **can't be analysed** |
| File can't be checked | Xray can't look inside the file (`.wim`, ansible `.tar.gz`, `.pom`) | Publish an SBOM for it |
| Nothing found inside | No outside libraries found; for C/C++ and mobile apps this usually means they are compiled in | Publish an SBOM from the build, or confirm it uses no outside code |
| Expected libraries are missing | The registry says the component contains a language, but no library of that kind was found | Publish an SBOM for that part, or correct the registry label |
| Full library list not available | Mobile app (iOS, Dart) or compiled C/C++ code that our sources can't list completely | Publish an SBOM from the build |
| Only the build's list used | Xray hasn't indexed the file | **Report it to us**, so we can trigger the scan and find out why Xray didn't scan it |
| Licenses unknown | Xray has no license for 10% or more of the libraries | Add licenses through registry overrides, or publish an SBOM that carries them |
| Some files couldn't be identified | 10% or more of the outside files were recognised only by checksum | Review those files and add registry overrides for the ones that matter, or fix how you build; **consult us** |
| No build record | Xray scanned the file, but no build was found for it | Publish build-info for the build, or set its `build.name` and `build.number` properties |

## Reading the result

**Open `license-report.html`.** It is the readable report, one page per component version, and the first place to look.

### The readable report

`license-report.html` is a single page you can open in any browser. It shows:

- the status, the trust level and its reasons;
- the number of libraries per verdict;
- every library that **isn't allowed**, with its licenses and the files it ships in;
- libraries whose sources disagree, libraries allowed by an exception, and missing license texts;
- every third-party library of each released file, with its licenses.

An excluded or failed report gets a short page that says why.

### In the build log

The step prints the result: the trust level, the library counts, and one `WARNING:` line for every library that isn't allowed.

- Lines starting with `WARNING:` are worth reading. In a quick check, a file Xray hasn't indexed yet is not a warning: the full report at RC waits for it.
- Lines starting with `ERROR: License check fails the build:` say **why the build failed**.
- A violation marked `(preliminary: Xray has not scanned these files yet)` comes from a quick check and never fails a build.

### In the build artifacts

The step writes its output to the `license-report` folder:

| File | Contents |
| --- | --- |
| `license-report.html` | The readable report |
| `license-report.json` | The same report as data, for tools |
| `<component>-<version>-licenses.zip` | The license files, full report only (see below) |
| `dms/` | What the release publishes to DMS |

The license zip holds:

- `license-report.html`;
- `NOT-CHECKED.txt`, which lists any released file that could not be read and why, so "not checked" is never confused with "nothing found";
- **one zip per released file**, with `THIRD-PARTY.txt`, `licenses.xml`, the license texts and `THIRD-PARTY-NOTICES.txt` inside. A Maven file or docker image's zip is named after its name in DMS, such as `acme-server-2.4.0-licenses-zip.zip`.

### In DMS and the Delivery Portal

Release Checklist and Release **publish the license files to DMS**, next to the component's distribution.

- Each **distribution artifact the components registry declares** (its Maven coordinates or docker image) gets its own license zip, of type `compliance-artifacts`.
- The zip's artifactId and classifier follow the distribution artifact:

  | Distribution artifact | License zip in DMS |
  | --- | --- |
  | `com.openwaygroup.x:app:zip` | `app` : `licenses-zip` |
  | `com.openwaygroup.x:app:tar.gz:linux` | `app` : `licenses-tar_gz-linux` |
  | image `octopusden/app/app-server:1.2` | `app-server` : `licenses-docker` |

- Characters other than letters, digits, `_` and `-` become `_`. When two distribution artifacts would get the same name, the group or image path is added to the classifier, such as `licenses-zip-com_a`.
- The readable report goes to DMS as well, as type `report` with artifactId `license-report`.
- Only **explicit external** components publish, as for the rest of the distribution.
- **Nothing to publish never fails the release**: an excluded component, a failed report, a service that can't be reached, or no declared distribution artifact gives a warning. A failed upload fails the step.

The Delivery Portal will include the license files in the delivered distribution; that part is not live yet.

## When the check fails

RC, Release Checklist and Release fail on a **license that is not allowed**, and when **nothing could be checked**, so nothing ships unchecked.

| What you see | What it means | What to do |
| --- | --- | --- |
| `... is NOT_ALLOWED (...)` | A library's license is not allowed | **Replace the library**, or ask for an exception in the license registry if its use is acceptable |
| `no released file could be read (trust NONE)` | The service found nothing it could check for this version | Fix the reason printed above it, usually the build name or the registered coordinates (see [Trust levels](#trust-levels)) |
| `License service unavailable for ...` | The service could not be reached, was busy, or the report timed out | **Rerun the build, and report the problem to us.** At Build this never fails |
| `License report for ... FAILED: ...` | Artifactory or Xray could not be read | **Rerun the build, and report the problem to us** |

## What is skipped

Some components are out of scope. For them the step prints `License report for <component>:<version> skipped: <reason>`, and **the build passes**. The first rule that matches wins:

| Reason printed | When |
| --- | --- |
| `Archived component` | The component is archived in the components registry |
| `Internal component: its distribution is not external` | The component isn't delivered to customers |
| `Built with WHISKEY` | The component's build system is WHISKEY |
| `Test component` | The components registry marks it as a test component |
| `Documentation component` | The component id starts with `doc_` or `doc-` |
| A reason from the service's configuration | The component is listed in the service's configured exclusions, such as document formats that ship no code |

## Known gaps

- **Only files published to Artifactory are checked.** Anything delivered another way isn't analysed.
- **C/C++ and mobile apps (iOS, Dart)** are mostly invisible to Xray. Without an SBOM from the build the list stays incomplete, and the trust level says so.
- The quick check at Build only sees what Xray has indexed at that moment, so most of its findings are preliminary. The full answer comes at RC.
- **No license zip for DEB and RPM distributions, file-share distributions, or files with no libraries** (such as a config file). Their licenses are not published to DMS.
- **A rerun after the version is published fails if the license content changed**, because DMS doesn't replace a published compliance artifact. A rerun with the same content passes.
- Publishing to the Delivery Portal is not live yet.
