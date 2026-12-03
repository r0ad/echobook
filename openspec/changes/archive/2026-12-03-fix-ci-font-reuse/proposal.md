# Fix CI: Linux OTF fonts and remaining REUSE metadata

## Why

The second public CI run exposed two real portability gaps:

1. On Ubuntu, `CjkFontResolver` selects the Noto CJK **OpenType/CFF** font, and `PDType0Font` subsetting at save time throws `OTF fonts do not have a glyf table`. Windows passed only because it found `simhei.ttf` (TrueType).
2. Files added in later changes (`server/**`) lack SPDX headers, so REUSE fails file by file.

Both would hit any Linux self-hoster, not just CI.

## What Changes

- Embed OpenType/CFF fonts without subsetting (`PDType0Font.load(doc, font, false)`), keep subsetting for TrueType (`.ttf`/`.ttc` with glyf).
- Register `server/**` as AGPL-3.0-or-later in `REUSE.toml` instead of chasing individual files.

## Impact

- `CjkFontResolver`, `REUSE.toml`. No API change.
