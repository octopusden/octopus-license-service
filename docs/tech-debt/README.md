# Tech debt

Deferred work, one file per item, numbered `TD-NNN`. Code points at an item by its number where a reader would question the shortcut; a `TODO` is never used.

| ID | Item | Status |
| --- | --- | --- |
| [TD-001](001-read-license-registry-through-vcs-facade.md) | Read the license registry through octopus-vcs-facade, not Bitbucket directly | Open, must do |
| [TD-002](002-revisit-prototype-scan-rules.md) | Revisit the prototype's scan rules once parity is shown | Open, should do |
| [TD-003](003-record-failed-license-lookups.md) | Record a failed license lookup, so it never reads as an unknown license | Open, should do |
| [TD-004](004-store-link-only-license-texts.md) | Store the link-only license texts in the license registry | Open, should do |
| [TD-005](005-judge-jdk-files-per-image-layer.md) | Tie a JDK file to a JDK package in the same image layer | Open, should do |
| [TD-006](006-tell-a-nested-aar-from-our-own.md) | Tell a dependency's `classes.jar` from our own `.aar`'s | Open, could do |
| [TD-007](007-name-stored-copies-by-repository-type.md) | Take a Maven name from a stored copy only in a Maven repository | Open, should do |
| [TD-008](008-read-jars-by-range.md) | Read a jar's license files by HTTP Range instead of streaming it whole | Open, could do |
