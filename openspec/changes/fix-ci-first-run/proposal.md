# Fix the first public CI run

## Why

The first GitHub Actions run on `r0ad/echobook` failed for three avoidable reasons:

1. `server/mvnw` was committed without the executable bit, so Linux runners get `Permission denied` before Maven starts.
2. The docs job passes `--exclude-mail`, which lychee v0.24 no longer accepts; the checker exits 2 before scanning anything.
3. REUSE reports three files without licensing information (`scripts/check_desktop_bundle.sh`, `server/.../common/ErrorCode.java`, one archived OpenSpec spec).

None of these are product defects, but a red badge on a freshly published repository is the wrong first impression.

## What Changes

- Mark `server/mvnw` (and the bash scripts) executable in git.
- Remove the removed lychee flag.
- Add SPDX headers to the two code/script files; register `openspec/**` as CC-BY-4.0 in `REUSE.toml`.

No runtime behavior changes.

## Impact

- `.github/workflows/ci.yml`, `REUSE.toml`, `scripts/check_desktop_bundle.sh`, `server/eb-common/.../ErrorCode.java`, file modes.
