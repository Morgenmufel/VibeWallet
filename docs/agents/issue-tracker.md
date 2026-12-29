# Issue Tracker

Keep one directory per feature under `.scratch/<feature-slug>/`. Save the spec
as `spec.md` and each ticket as `issues/<NN>-<slug>.md`, starting at `01`.
Publish a spec or ticket by creating its file. Read tickets by path or by
number within the feature.

Record triage state in a `Status:` line near the top using `triage-labels.md`.
Append discussion under `## Comments`.

## Wayfinding

Keep the map at `.scratch/<effort>/map.md` and its tickets in the effort's
`issues/` directory. Record `Type:` as `research`, `prototype`, `grilling`,
or `task`. List blockers as `Blocked by: NN, NN`. A ticket is unblocked when
all listed blockers are resolved.

Take the first open, unblocked, unclaimed ticket by number. Set
`Status: claimed` before starting. On completion, add `## Answer`, set
`Status: resolved`, and link the answer with a short summary under
`## Decisions so far` in the map.
