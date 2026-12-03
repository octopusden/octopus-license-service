## Context

- `PackageScope.of(library)` decides per library whether it counts: `docker` → `IMAGE_LAYER`, `rpm`/`deb`/`alpine` → `OS_PACKAGE`, `pypi` found only in images by the image scan → `BASE_IMAGE_PYTHON`, else `COUNTED`. It sees one library and the released files, not the other libraries.
- `ChecksumNamer.name(table)` asks Artifactory `bySha256` for every checksum-only id that is not named after an internal group.
- A solution distribution packs its images with `docker save` into `images.tar` inside a zip or tgz. Xray unpacks it as a generic archive: each layer is a nested `<sha256>.tar` (or `<dir>/layer.tar` in the older format), and a layer in which Xray recognised nothing is reported as `generic://sha256:…/<sha256>.tar`.
- An image built on an OpenJDK rpm lists the rpm (`pkg:rpm/java-17-openjdk-headless@…`), which is already `OS_PACKAGE`; the JDK's jars inside it come back as checksum-only files.
- Seen in the run of all external components: 229 layer rows, and 96 rows of 23 distinct JDK file names, `jrt-fs.jar` alone in 20 components.

## Goals / Non-Goals

**Goals:**
- Files that are not libraries leave the violations, as the layers of a released image already do.
- A JDK file is skipped only with evidence that an operating-system package brought it.

**Non-Goals:**
- Reading inside layers: what Xray recognised there is already listed and judged.
- Telling which JDK vendor or version a file belongs to.

## Decisions

### 1. One layer predicate, in the inventory model

- `PackageId.ChecksumOnly.isImageLayer`: the file name is 64 lowercase hexadecimal characters followed by `.tar`, or is `layer.tar`.
- In the inventory model so both callers share it: `ChecksumNamer` (inventory) and `PackageScope` (evaluation, which already depends on the inventory model).
- Matched on the file name only, as Xray gives it: no path is available for a checksum-only id.

### 2. Layers get `IMAGE_LAYER`, and are not looked up

- `PackageScope.of`: a checksum-only id with `isImageLayer` → `IMAGE_LAYER`, before the type rules.
- `ChecksumNamer.name`: a layer is skipped before the internal-file-name check, so no `bySha256` call is made for it. A layer is never stored on its own in Artifactory, so the call could only find nothing.
- Never ours either: a layer is dropped before ownership matters.

### 3. JDK files go with a JDK OS package found in the same released files

- `PackageScope` takes the inventory's libraries next to its released files and computes once the set of released files holding a JDK OS package: a library of type `rpm`, `deb` or `alpine` whose name after its last `/`, ignoring case, contains `jdk`, starts with `java-` and a digit, or has the word `jre`.
- `jre` as a word and `java-` as a prefix catch JRE-only packages (`temurin-17-jre`, `default-jre-headless`, `java-17-amazon-corretto-headless`); plain `java` or `jre` anywhere would also take `javascript-common` or `libjreen`. (added on review)
- `java-` counts only before a version: `java-common` and `java-wrappers` hold no runtime, and taking them would skip a JDK the component bundles itself. An rpm purl carries a vendor namespace (`amazon/java-17-amazon-corretto-headless`), so the name is read after the last `/`. (added on review)
- The name is read from the rendered id, not only a parsed purl: a purl without a version (`pkg:deb/debian/openjdk-17-jre-headless`) is valid, but parses as unrecognized. (added on review)
- A checksum-only id whose file name is in `JDK_FILE_NAMES` gets `OS_PACKAGE` when `foundIn` is not empty and every entry of it is in that set.
- `JDK_FILE_NAMES`, the 23 names seen in the run: `jrt-fs.jar`, `rt.jar`, `tools.jar`, `charsets.jar`, `cldrdata.jar`, `dnsns.jar`, `dt.jar`, `jaccess.jar`, `jce.jar`, `jconsole.jar`, `jfr.jar`, `jsse.jar`, `local_policy.jar`, `US_export_policy.jar`, `localedata.jar`, `management-agent.jar`, `nashorn.jar`, `resources.jar`, `sa-jdi.jar`, `sunec.jar`, `sunjce_provider.jar`, `sunpkcs11.jar`, `zipfs.jar`.
- Evidence per released file, not "found only in images": the solution tgz files hold the images inside `images.tar`, so the released file is a tgz, not an image. "Only in images" would cover 23 of the 96 rows.
- Counted as an OS package: it adds to the OS package total and to the skipped count of each file, as the rpm itself does. The report still shows that something was set aside.

### 4. `javafx-swt.jar` is not a JDK file

- JavaFX is not part of an OpenJDK rpm; a component bundling it ships it itself. It stays unidentified, to be declared by its build.

## Out of Scope

- Layers or JDK files that are not checksum-only (Xray named them): judged as today.
- A JDK unpacked by the component itself, with no OS package: stays unidentified.

## Risks / Trade-offs

- A released file holding a JDK rpm and a separately bundled JDK of the same file names: the bundled one is skipped too. Accepted: both are the same JDK files under the JDK's license, and the rpm's presence is the stronger signal of how the JDK arrived. Narrowing to the image layer needs per-layer tracking: TD-005.
- A JDK OS package named with neither `jdk`, `jre` nor `java-` and a version: its files stay unidentified. Accepted as the safe direction; the name test is widened when one is seen.
- The saved run omits OS packages, so the JDK rule cannot be measured offline. Measured by rerunning the 20 components with `jrt-fs.jar` (task 4).
