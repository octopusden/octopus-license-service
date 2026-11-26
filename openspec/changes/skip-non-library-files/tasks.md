## 1. Layer predicate (Decision 1)

- [ ] 1.1 Write failing unit tests in `PackageIdTest`:
  - [ ] 1.1.1 a checksum-only file named 64 lowercase hexadecimal characters and `.tar` is a layer
  - [ ] 1.1.2 `layer.tar` is a layer
  - [ ] 1.1.3 63 or 65 hexadecimal characters, upper case, or `.tar.gz` is not a layer
  - [ ] 1.1.4 `config-bundle.tar` is not a layer
- [ ] 1.2 Implement `model/PackageId.kt` — `ChecksumOnly.isImageLayer`.
- [ ] 1.3 Confirm `:license-inventory:test` passes.

## 2. Layers leave the scan and the assessment (Decision 2)

- [ ] 2.1 Write failing unit tests:
  - [ ] 2.1.1 `ChecksumNamerTest`: a layer is never passed to `bySha256`
  - [ ] 2.1.2 `ChecksumNamerTest`: a non-layer `.tar` is still looked up
  - [ ] 2.1.3 `PackageScopeTest`: a checksum-only layer is `IMAGE_LAYER`
  - [ ] 2.1.4 `LicenseEvaluatorTest`: a layer is not listed, not counted in any skipped total, and not `UNIDENTIFIED`
- [ ] 2.2 Implement:
  - [ ] 2.2.1 `impl/completing/ChecksumNamer.kt` — skip layers first
  - [ ] 2.2.2 `evaluation/impl/PackageScope.kt` — layer → `IMAGE_LAYER` before the type rules
- [ ] 2.3 Confirm `:license-inventory:test` and `:license-evaluation:test` pass.

## 3. JDK files with a JDK OS package (Decisions 3, 4)

- [ ] 3.1 Write failing unit tests in `PackageScopeTest`:
  - [ ] 3.1.1 `jrt-fs.jar` found only in a tgz that also holds `pkg:rpm/java-17-openjdk-headless` is `OS_PACKAGE`
  - [ ] 3.1.2 the same with a `deb` `openjdk-17-jre-headless` and an `alpine` `openjdk17-jre`
  - [ ] 3.1.3 a JDK package name in mixed case (`Java-11-OpenJDK`) counts
  - [ ] 3.1.4 `jrt-fs.jar` in a zip with no JDK OS package is `COUNTED`
  - [ ] 3.1.5 `rt.jar` in two files, only one holding a JDK OS package, is `COUNTED`
  - [ ] 3.1.6 `jrt-fs.jar` with an empty `foundIn` is `COUNTED`
  - [ ] 3.1.7 `javafx-swt.jar` next to a JDK OS package is `COUNTED`
  - [ ] 3.1.8 a JDK file name that Xray named (a purl, not checksum-only) is not affected
  - [ ] 3.1.9 `LicenseEvaluatorTest`: a skipped JDK file adds to the OS package total and to each file's skipped count
- [ ] 3.2 Implement `evaluation/impl/PackageScope.kt` — takes the libraries; the files holding a JDK OS package computed once; `JDK_FILE_NAMES`.
- [ ] 3.3 `evaluation/LicenseEvaluator.kt` — pass `inventory.libraries` to `PackageScope`.
- [ ] 3.4 Confirm `:license-evaluation:test` passes.

## 4. Measure against the run of all external components

- [ ] 4.1 Rerun the components with layer or JDK rows against a service with this change; diff their summaries with the saved run.
- [ ] 4.2 Confirm the 229 layer rows are gone, count how many of the 96 JDK rows moved to OS packages, and that no other library changed verdict. Record the numbers here.

## 5. Finalize

- [ ] 5.1 `./gradlew build` and `./gradlew qualityCheck` green.
- [ ] 5.2 Out of scope holds: libraries Xray named are untouched by both rules (tests 2.1.2, 3.1.8).
- [ ] 5.3 TD-002 lists both rules as departures from the prototype, with the measurement of 4.2.
