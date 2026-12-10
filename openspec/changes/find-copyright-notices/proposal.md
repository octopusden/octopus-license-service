## Why

The license files name each third-party library and its license, but not the library's copyright notice. Most of the licenses we allow make shipping that notice a condition of use:

- MIT, the BSD family and similar: the copyright notice next to the license text;
- Apache-2.0: the library's `NOTICE` file, when it has one;
- EPL, LGPL, MPL, CDDL and similar: the notices kept intact.

Today nobody ships them. Neither the license plugins nor the service writes them, so a distribution carries the license texts without the notices those licenses ask for.

A prototype checked where these notices can come from, on 6,974 library versions used by 338 components:

- 83% of them name a holder in their own license files or source file headers;
- a spot check agreed with the sources every time it could compare.

This change makes the service find them and ship them with the license files.

## What Changes

**Part A: which libraries need what**

- The license registry gets two lists, one license per line, read the same way as `licenses-whitelist.txt`. Names are matched as the whitelist's are, so a synonym counts too.
  - `licenses-copyright.txt`: licenses whose libraries' copyright holders must ship with the license text. First content: MIT, the BSD family and the rest of the prototype's "notice" group, and the "intact" group (EPL, LGPL, MPL, CDDL…).
  - `licenses-notice-file.txt`: licenses whose libraries' `NOTICE` file must ship. First content: Apache-2.0 and GWT.
- A library is looked up when its verdict is `ALLOWED` and one of its licenses is on either list. Our own libraries (`INTERNAL`) and violations are never looked up.
- With neither list in the registry, nothing is looked up.

**Part B: finding the notice, a new module**

- New `engine/notices` (`:license-notices`): finds the copyright notice of each library version. It reads Artifactory only.
- Two layers, strongest evidence first:
  1. **License files**: the library's own `LICENSE`, `NOTICE`, `COPYING` and `COPYRIGHT` files and their copyright lines. These are cross-checked against the source headers: a holder who heads at least 1 in 5 of the library's code files, and whom no license-file line covers, is added (Spring's "the original author or authors", OpenTelemetry, JUnit).
  2. **Source headers**: the copyright lines in the first 40 lines of each code file. Holders that head at least 1 in 5 of the files that have a header are kept, at most 5.
- When both layers find nothing, the library gets one of three labels. These are labels only: the library is named with its label in words instead of a copyright line (Part C), and nothing else is checked.
  - `NONE_IN_SOURCES`: its source code was read and names no holder.
  - `NO_SOURCES`: the package was read, but it has no source code to read (mostly Maven without a `-sources.jar`).
  - `UNKNOWN`: nothing could be read.
- A library's own `NOTICE` file is read with its license files; it ships only for a license on `licenses-notice-file.txt` (Part E).
- Each package is read once, as a stream, keeping only its license files and the first 40 lines of each code file. Answers are kept in memory per library version, since a released version's files never change.
- An Artifactory failure while reading a library labels it `UNKNOWN`, unless what was read already names a holder. The report still finishes, and the next report reads it again.
- A report waits at most 10 minutes for its lookups (a setting); a library still being read by then is `UNKNOWN` for that report.
- Only a `FULL` report looks anything up. A `CHECK` report writes no files, so it reads nothing extra.

**Part C: the copyright holders go into the license text, one per license**

- Each folder already holds one text file per license (`mit - mit.txt`). For a license on `licenses-copyright.txt`, that file now carries the copyright of **every library of that folder with that license**, followed by the license text once:

  ```
  is-number (pkg:npm/is-number@7.0.0):
    Copyright (c) 2014-present, Jon Schlinkert.
  kind-of (pkg:npm/kind-of@6.0.3):
    Copyright (c) 2014-2017, Jon Schlinkert.
  left-pad (pkg:npm/left-pad@1.3.0):
    No copyright notice in its license files or source code.

  Permission is hereby granted, free of charge, …
  ```

- The holders go where the text's `${COPYRIGHT}` line is (Part D). A text without that line (EPL, LGPL…) gets them above the text.
- HTML texts from the registry (ICU, EDL-1.0) get the same, as HTML: the holders in a `<pre>` element where `${COPYRIGHT}` is, or right after `<body>` when there is none.
- A text downloaded from a URL (H2-1.0, GWT…) is left as it was downloaded, and a license with no text has nothing to fill. Their holders go into a file of their own next to it, `<license> - copyright.txt` (`h2-1.0 - copyright.txt`), so no holder is dropped.
- A library with no holder is listed with its label in words, so the list is complete.
- A dual-licensed library is listed in each of its licenses' files that is on the list.
- File names, and which license text files a folder holds, don't change; the only new files are those `- copyright.txt` files and `THIRD-PARTY-NOTICES.txt` (Part E).

**Part D: one copyright placeholder**

- The registry's license texts mark where the copyright notice goes with a line holding only `${COPYRIGHT}`. Today each text has its own form (`Copyright <YEAR> <COPYRIGHT HOLDER>`, `Copyright (c) $YEAR $OWNER`, `Copyright (c) [year] [copyright holders]`); the registry change replaces them with this one line.
- Where the license is on `licenses-copyright.txt`, the line is replaced by the holders (Part C). Everywhere else, the line is removed. Once the registry uses the token, no shipped file shows `${COPYRIGHT}` or a `<COPYRIGHT HOLDER>`-style template.

**Part E: `THIRD-PARTY-NOTICES.txt`, NOTICE files only**

- Each folder gets `THIRD-PARTY-NOTICES.txt` when `licenses-notice-file.txt` lists any license. It holds the `NOTICE` file text of each library of the folder whose license is on that list and that has one. Each library has its own section with its own NOTICE:

  ```
  ================================================================================
  spring-core (org.springframework:spring-core:6.1.3)
  NOTICE (META-INF/NOTICE.txt):
  Spring Framework 6.1.3
  Copyright (c) 2002-2024 Pivotal, Inc.
  …

  ================================================================================
  commons-io (commons-io:commons-io:2.15.1)
  NOTICE (META-INF/NOTICE.txt):
  Apache Commons IO
  Copyright 2002-2023 The Apache Software Foundation
  ```

- Copyright holders are not repeated here: they live in the license texts (Part C).
- A library on that list whose package could not be read is named at the end as not checked, so the file never claims it has no `NOTICE`.

**Part F: `licenses.xml` points at the file in the folder**

- A license's `<url>` becomes the name of its text file in the same folder (`epl-1.0 - epl-1.0.txt`), not its path in the registry (`licenses/EPL-1.0.txt`), so a reader of the zip can open it.
- A text at a URL that was downloaded points at its file too; one that could not be downloaded keeps its URL; a license with no registry entry has no `<url>`, as before.
- `THIRD-PARTY.txt` is unchanged.

**Not done**

- **ClearlyDefined** (the prototype's third layer): it filled 1% of versions, its "no copyright" answer was wrong in 20 of 26 checks, and calling it needs internet access from the cluster.
- **Nearest version** (the prototype's fourth layer, copying a holder from another version of the same library): one report sees only its own component's versions, where 29 of the prototype's 197 such answers would have been found. Looking across reports would make the answer depend on what the service happened to see before.

## Affected areas

- **New module `engine/notices` (`:license-notices`):**
  - depends on `:license-evaluation` (its model, and through it the inventory's and the policy's), and on `commons-compress` to read tar;
  - never on `core`, `server`, Spring or `:license-files`.
- **`:license-policy-registry`:** reads `licenses-copyright.txt` and `licenses-notice-file.txt` into `LicensePolicy`, which answers whether a license requires its holders, its NOTICE file, or neither.
- **`:license-files`:**
  - `LicenseFilesWriter.write` takes the notices found;
  - the license texts carry the holders of their libraries, or drop the `${COPYRIGHT}` line;
  - new `THIRD-PARTY-NOTICES.txt`, with the NOTICE files;
  - `licenses.xml`'s `<url>` names the text file in the folder;
  - depends on `:license-notices` (its model only).
- **`server`:**
  - `EvaluatingLicenseReportGenerator` finds the notices between the evaluation and the files, for `FULL` only;
  - wiring and settings for the lookup (parallel reads, cache size, and the Artifactory repository of each package type, required from Spring Cloud Config);
  - new metric `license.notices.lookups{outcome}`.
- **`docs/architecture.md`:** the new module, its row and rules, the request flow, the metric.
- **Behaviour change for callers:**
  - in a `FULL` report, once the registry has the lists, each license text on `licenses-copyright.txt` carries its libraries' holders, and each folder gains `THIRD-PARTY-NOTICES.txt`;
  - `licenses.xml`'s `<url>` changes from the registry path to the file name in the folder, for every report: a tool that resolved it against the registry must read the folder instead;
  - a license text no longer shows its placeholder line, once the registry uses `${COPYRIGHT}`;
  - the summary and the runner are unchanged;
  - the first `FULL` report of a component takes longer (estimated 1–2 minutes for a typical component of ~110 versions, up to ~5 for a large one of ~340; the runner waits 30 minutes), and later reports reuse what was read.

## Out of scope

- **ClearlyDefined and nearest version:** see "Not done".
- **Manual holders for libraries without sources:** they need a place to keep answers, which the service doesn't have (it stores nothing). It belongs to a later precompute into the license registry, if `NO_SOURCES` needs fixing.
- **Holders of Apache-2.0 libraries in the Apache text:** Apache-2.0 asks for the NOTICE file, so it starts on `licenses-notice-file.txt` only. Adding it to `licenses-copyright.txt` too is a registry edit, no code.
- **Failing a build on a missing notice:** the labels are information for reviewers, not violations.
- **Counts in the summary:** the license texts already name each library's outcome, and the metric counts the lookups.
- **Our own libraries and violations:** we don't ship notices for our own code, and a violation has to be fixed before its notice matters.
- **Package types other than Maven, Go, npm, PyPI and pub:** 6 of the prototype run's 6,974 versions had another type (cpp, cocoapods), which Artifactory doesn't hold. Another type gets `UNKNOWN`.

## Rollout note

- The feature is off until the license registry has the two lists. Deploying the service changes nothing before that but `licenses.xml`'s `<url>`.
- **Spring Cloud Config's `license-service.yml` gets `license-service.notices.repositories` first** (`maven`, `npm`, `golang`, `pypi`, `pub`: today `maven-virtual`, `npm`, `go-virtual`, `pypi`, `pub-virtual`). Without them the service doesn't start.
- **Deploy the service before the registry change.** A service without this change would ship the `${COPYRIGHT}` line as it is.
- The license registry change, in its own repository:
  - adds `licenses-copyright.txt` (the prototype's notice and intact groups) and `licenses-notice-file.txt` (its apache group: Apache-2.0, GWT);
  - replaces each text's own copyright placeholder line with `${COPYRIGHT}` (MIT, MIT-0, 0BSD, BSD-2-Clause, BSD-3-Clause, UPL-1.0 today), and the sample holder of the HTML texts (ICU.html's IBM line, EDL-1.0.html's Eclipse Foundation line) with `${COPYRIGHT}` on a line of its own, outside any `<p>`. Placeholders inside an appendix ("How to apply", as in Apache-2.0, EPL, LGPL) stay: they aren't the notice.
- Until the registry uses `${COPYRIGHT}`, a text keeps its old placeholder line, and the holders are written above the text.
- The license plugins ship the registry's texts as they are, so once the registry uses `${COPYRIGHT}`, their texts show that line where they showed `Copyright <YEAR> <COPYRIGHT HOLDER>` before. Accepted: the plugins are not changed.
- A name on a list that no library's license matches changes nothing; a license missing from both lists only means its libraries ship without holders or NOTICE, as today.
