# TD-005: tie a JDK file to a JDK package in the same image layer

## Status

Open. **Should do** once the scan knows which layer each library came from.

## Context

A checksum-only file named as a JDK file is skipped when every released file it was found in also holds a JDK OS package (`openspec/changes/skip-non-library-files/design.md`, Decision 3). The evidence is per released file on purpose: a solution packs its images inside a tgz, so the image is not the released file.

A JDK the component bundles by hand next to an image's JDK package is skipped too. Example: a `dist.tgz` holding an image with `java-17-openjdk` and, beside it, an Oracle `jre1.8/lib/rt.jar`. Both are found in `dist.tgz`, so the `rt.jar` is never checked against the policy.

## What to do

- Record, per library, the image and layer it was found in, not only the top-level released file.
- Skip a JDK file only when a JDK OS package was found in the same layer.

## Acceptance

- The example above counts the Oracle `rt.jar`.
- A JDK file inside an image layer next to that layer's JDK package is still skipped.

## Risk

Today: can under-report. A hand-bundled JDK next to an image's JDK package is not judged.
