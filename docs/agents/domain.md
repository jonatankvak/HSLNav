# Domain Docs

How engineering skills consume HelStop's domain documentation before exploring, designing, or reviewing code.

## Before exploring, read these

- **`GLOSSARY.md`** at the repo root: authoritative domain language for HelStop.
- **`docs/adr/`**: architectural decision records touching the area you are working in.

## File structure

Single-context repo:

```text
/
├── GLOSSARY.md
└── docs/
    └── adr/
        ├── 0001-ci-cd-verification-and-release-pipeline.md
        ├── 0002-stops-only-v1-domain-model.md
        ├── 0003-caching-and-storage-architecture.md
        ├── 0004-ride-based-journeys.md
        └── 0006-diagnostics-with-consent.md
```

## Use the glossary's vocabulary

When naming a domain concept in an issue, spec, refactor proposal, hypothesis, test, or code symbol, use the canonical term from `GLOSSARY.md`. Do not drift to synonyms listed under `_Avoid_`.

If a needed concept is missing from `GLOSSARY.md`, either reconsider inventing new vocabulary or resolve and record it through `/domain-modeling`.

## Flag ADR conflicts

If a proposal contradicts an existing ADR, surface it explicitly instead of silently overriding it:

> _Contradicts ADR-0003 (caching and storage architecture), but worth reopening because…_

## When an ADR is superseded

When a decision changes, write a new ADR for the new decision, note the old approach in its `Considered options` section ("we did this, and dropped it, because..."), and delete the superseded ADR file. Git history keeps it.
