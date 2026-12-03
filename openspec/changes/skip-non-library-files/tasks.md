## 1. Layer predicate (Decision 1)

- [x] 1.1 Write failing unit tests in `PackageIdTest`:
  - [x] 1.1.1 a checksum-only file named 64 lowercase hexadecimal characters and `.tar` is a layer
  - [x] 1.1.2 `layer.tar` is a layer
  - [x] 1.1.3 63 or 65 hexadecimal characters, upper case, or `.tar.gz` is not a layer
  - [x] 1.1.4 `config-bundle.tar` is not a layer
- [x] 1.2 Implement `model/PackageId.kt` — `ChecksumOnly.isImageLayer`.
- [x] 1.3 Confirm `:license-inventory:test` passes. Green, no infrastructure.

## 2. Layers leave the scan and the assessment (Decision 2)

- [x] 2.1 Write failing unit tests:
  - [x] 2.1.1 `ChecksumNamerTest`: a layer is never passed to `bySha256`
  - [x] 2.1.2 `ChecksumNamerTest`: a non-layer `.tar` is still looked up
  - [x] 2.1.3 `PackageScopeTest`: a checksum-only layer is `IMAGE_LAYER`
  - [x] 2.1.4 `LicenseEvaluatorTest`: a layer is not listed, not counted in any skipped total, and not `UNIDENTIFIED`
- [x] 2.2 Implement:
  - [x] 2.2.1 `impl/completing/ChecksumNamer.kt` — skip layers first
  - [x] 2.2.2 `evaluation/impl/PackageScope.kt` — layer → `IMAGE_LAYER` before the type rules
- [x] 2.3 Confirm `:license-inventory:test` and `:license-evaluation:test` pass. Green; 2.1.4 passed on first run, since `PackageScope` (2.2.2) already dropped the layer.

## 3. JDK files with a JDK OS package (Decisions 3, 4)

- [x] 3.1 Write failing unit tests in `PackageScopeTest`:
  - [x] 3.1.1 `jrt-fs.jar` found only in a tgz that also holds `pkg:rpm/java-17-openjdk-headless` is `OS_PACKAGE`
  - [x] 3.1.2 the same with a `deb` `openjdk-17-jre-headless` and an `alpine` `openjdk17-jre`
  - [x] 3.1.3 a JDK package name in mixed case (`Java-11-OpenJDK`) counts
  - [x] 3.1.4 `jrt-fs.jar` in a zip with no JDK OS package is `COUNTED`
  - [x] 3.1.5 `rt.jar` in two files, only one holding a JDK OS package, is `COUNTED`
  - [x] 3.1.6 `jrt-fs.jar` with an empty `foundIn` is `COUNTED`
  - [x] 3.1.7 `javafx-swt.jar` next to a JDK OS package is `COUNTED`
  - [x] 3.1.8 a JDK file name that Xray named (a purl, not checksum-only) is not affected
  - [x] 3.1.10 a JDK package named `jdk-17`, without `openjdk`, counts (added on review)
  - [x] 3.1.9 `LicenseEvaluatorTest`: a skipped JDK file adds to the OS package total and to each file's skipped count
- [x] 3.2 Implement `evaluation/impl/PackageScope.kt` — takes the libraries; the files holding a JDK OS package computed once; `JDK_FILE_NAMES`.
- [x] 3.3 `evaluation/LicenseEvaluator.kt` — pass `inventory.libraries` to `PackageScope`.
- [x] 3.4 Confirm `:license-evaluation:test` passes. Green, the parity tests included: no parity fixture holds a layer or a JDK file.

- [x] 3.5 JRE-only packages hold a JDK too (added on review):
  - [x] 3.5.1 `PackageScopeTest`: a JDK file next to `temurin-17-jre`, `default-jre-headless` or `java-17-amazon-corretto-headless` is an OS package
  - [x] 3.5.2 `PackageScopeTest`: a JDK file next to `javascript-common` or `libjreen-qt5-1` is counted
  - [x] 3.5.3 Implement in `PackageScope.isJdkOsPackage`; `:license-evaluation:test` green.
  - [x] 3.5.4 `java-common` and `java-wrappers` hold no JDK: `java-` counts only before a digit. `pkg:rpm/amazon/java-17-amazon-corretto-headless` holds one: the name is read after the vendor namespace. Red first, then green. (added on review)
  - [x] 3.5.5 A JDK package purl without a version, with or without qualifiers, holds a JDK: the name is read from the rendered id, since such a purl parses as unrecognized. Red first, then green. (added on review)

## 4. Measure against the run of all external components

- [ ] 4.1 Rerun the components with layer or JDK rows against a service with this change; diff their summaries with the saved run.
- [ ] 4.2 Confirm the 229 layer rows are gone, count how many of the 96 JDK rows moved to OS packages, and that no other library changed verdict. Record the numbers here.

## 5. Finalize

- [x] 5.1 `./gradlew build` and `./gradlew qualityCheck` green: 596 tests. `ktlintFormat` reflowed the JDK name list and the guard condition.
- [x] 5.2 Out of scope holds: libraries Xray named are untouched by both rules (tests 2.1.2, 3.1.8).
- [ ] 5.3 After 4.2: TD-002 lists both rules as departures from the prototype, with the measurement of 4.2.
