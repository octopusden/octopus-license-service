# TD-006: tell a dependency's `classes.jar` from our own `.aar`'s

## Status

Open. **Could do**; the nesting is rare.

## Context

A `classes.jar` found only in our released `.aar` files is ours (`openspec/changes/recognise-own-files/design.md`, Decision 6). `foundIn` names only the top-level released file, so a `classes.jar` from a dependency `.aar` bundled inside ours looks the same: `sdk.aar` bundling `vendor-lib.aar` makes the vendor's `classes.jar` ours.

Xray's artifact summary gives component ids only, not the path inside the archive, so the depth cannot be read today.

## What to do

- Find a source for the path of a component inside its archive.
- Count a `classes.jar` as ours only when it is a direct entry of our released `.aar`.

## Acceptance

- `sdk.aar` with its own `classes.jar` stays ours.
- The `classes.jar` of a `vendor-lib.aar` nested in `sdk.aar` is judged as third-party.

## Risk

Today: can under-report. A vendor's code nested this way is not judged.
