## Purpose

Which built image stands for a declared image. Limited to the image requirement of the inventory; the rest of that spec is unchanged.

## MODIFIED Requirements

### Requirement: Every image a convention build published is listed and read

The service SHALL list each file whose name ends in `manifest.json`, other than `list.manifest.json`, of a docker module or at a path ending in `manifest.json`, as the image `image:tag` given by its folder, and SHALL select it as `DOCKER_BUILD` whether or not it is declared. It SHALL mark the image declared when the image name equals a declared image's name and, if that declared image has a tag, the tags are equal too. Other files of a docker module SHALL NOT be listed.

#### Scenario: Image not in the docker field

- **WHEN** the docker build publishes `sample/portal/2.4.0-118/manifest.json` and the `docker` field is empty
- **THEN** the file `sample/portal:2.4.0-118` is listed, selected, not declared, and read

#### Scenario: Declared without a tag

- **WHEN** the `docker` field is `sample/portal`
- **THEN** the image `sample/portal:2.4.0-118` is declared, and `sample/portal` is not looked up again as a leftover

#### Scenario: Declared with another tag

- **WHEN** the `docker` field is `sample/portal:1.0` and the docker build publishes only `sample/portal:2.4.0-118`
- **THEN** `sample/portal:2.4.0-118` is listed, selected and read but not declared, and `sample/portal:1.0` is looked up as a leftover

#### Scenario: Layers

- **WHEN** the docker module also publishes layer blobs and `list.manifest.json`
- **THEN** none of them is listed
