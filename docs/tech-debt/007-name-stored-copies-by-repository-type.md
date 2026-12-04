# TD-007: take a Maven name from a stored copy only in a Maven repository

## Status

Open. **Should do** if the rerun of `openspec/changes/recognise-own-files/tasks.md` 6.1 shows the case.

## Context

`ChecksumNamer` names a checksum-only file from a stored copy's Maven path before it checks whether the copy is in one of our repositories (`openspec/changes/recognise-own-files/design.md`, Decision 5). Any path of three or more segments reads as group/artifact/version.

So our tool stored only in a generic repository at `tools/mytool/1.0/mytool-1.0.jar` becomes `pkg:maven/tools/mytool@1.0`, a third-party library with an unknown license. The order is kept on purpose: the other way round, a vendor jar uploaded to our repository would be taken as ours and its license hidden.

## What to do

- Read each repository's type from Artifactory.
- Take a Maven name only from a copy in a Maven repository; a copy in our generic repository proves the file ours.

## Acceptance

- `tools/mytool/1.0/mytool-1.0.jar` in an own generic repository is ours.
- A vendor jar in an own Maven repository at its Maven path is still named after its Maven id.

## Risk

Today: can over-report. Our own file can be flagged for review; a third-party license is never hidden.
