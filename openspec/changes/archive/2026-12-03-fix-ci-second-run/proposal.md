# Second public CI run: REUSE metadata for mvnw.cmd

## Why

REUSE still flags `server/mvnw.cmd` because the Windows wrapper script has no SPDX header and no annotation. The Maven download failure in the same run was a runner network blip (the pinned URL returns 200); rerunning the job is enough, but the REUSE gap must be closed first.

## What Changes

- Register `server/mvnw.cmd` as AGPL-3.0-or-later in `REUSE.toml`.

No behavior change.
