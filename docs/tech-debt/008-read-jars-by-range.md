# TD-008: read a jar's license files by HTTP Range instead of streaming it whole

## Status

Open. **Could do** if the first full report of a component takes too long, or Artifactory traffic is a concern.

## Context

`license-notices` streams each package whole and keeps only its license files and the first 40 lines of each code file (`openspec/changes/find-copyright-notices/design.md`, Decision 6). A stream needs no seeking, so one reader covers zip, jar, aar, wheel and tarballs.

The prototype read zip-likes by HTTP Range instead: the central directory, then only the license entries. The parity run (`tasks.md` 12.3) measured the difference:

| | Requests per version | Bytes per version |
| --- | --- | --- |
| Prototype, Range | ~7 | ~450 KB |
| Service, streamed | ~1.8 | ~870 KB |

At 16 parallel reads, the sample of 298 versions took 87 s: about 30 s for a typical component (~110 versions) and under 2 minutes for a large one (~340). Later reports reuse the cache.

## What to do

- For a jar or aar whose license files are wanted, read the zip's end record and central directory by Range, then the license entries only.
- Keep streaming the `-sources.jar`: it needs most entries' first lines anyway.
- Keep streaming whatever answers a Range request with `200` and the whole body: Go remote repositories ignore Range.

## Acceptance

- The parity test still reports 0 unexpected differences.
- Its bytes drop well below the streamed run's 260 MB, with Go modules read once each.

## Risk

None today: whole bodies are streamed, never buffered, so the cost is time and traffic, not memory or correctness.
