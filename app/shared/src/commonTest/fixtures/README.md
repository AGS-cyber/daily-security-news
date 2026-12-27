# Test fixtures

Verbatim copies of what the Vercel deploy serves at `/editions/2026-08-06.json`,
`/editions/2026-12-25.json`, and `/editions/index.json`. Copied byte for byte —
do not reformat them.

They exist so the Kotlin models are tested against real production output
(both historical editions without `collection`/`cves` and current editions with
per-source collection and CVE enrichment) rather than hand-written fixtures
alone, which is what catches drift between `src/types.ts` and the data classes
(`docs/app.md` §4).
