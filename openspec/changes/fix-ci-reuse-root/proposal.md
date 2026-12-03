# Complete REUSE coverage for root docs and scripts

## Why

REUSE still lists `.gitattributes`, `AGENTS.md`, `CHANGELOG.md` and `scripts/*.sh` as unannotated. These are repository metadata and tooling; licensing them explicitly closes the last gap.

## What Changes

- Extend root governance annotation to `AGENTS.md`, `CHANGELOG.md`, `.gitattributes`.
- Register `scripts/**` as AGPL-3.0-or-later.

No behavior change.
