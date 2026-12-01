## Purpose

Which sources a library's license names are kept apart by. Only the list of sources changes; how disagreements are judged is unchanged.

## MODIFIED Requirements

### Requirement: The scan keeps each source's license names

The inventory SHALL keep, for each library, the license names each source gave: Xray's binary scan, an SBOM, Xray's license database, a public registry for the library's version, a public registry for its latest version only. The joined names SHALL stay the union of them.

#### Scenario: Two sources

- **WHEN** Xray's scan names `GPL-3.0` and an SBOM names `MIT` for one library
- **THEN** the library holds `BINARY_SCAN: GPL-3.0` and `SBOM: MIT`, and its joined names are both

#### Scenario: Public registry

- **WHEN** no other source names a license for a Dart package and pub.dev names `BSD-3-Clause`
- **THEN** the library holds `PUBLIC_REGISTRY_LATEST: BSD-3-Clause` only
