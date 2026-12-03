# Publish EchoBook as a public open-source repository

## Why

The project is ready for its first public repository. The code, tests, installers and governance files exist, but the front page still reads like a design-stage project: stale status text, a quick start that no longer works, placeholder auth instructions, old repository URLs, and no release/checklist for making the repository public.

A visitor who lands on GitHub must be able to answer three questions in under a minute: **what is this, can I run it, and how do I trust it with family recordings?** Today the README answers "what" well, but "can I run it" and "is it current" need work.

This change is documentation-only: no product behavior, no production code, no dependency changes.

## What Changes

- Rewrite `README.md` for a public audience: accurate current status, working quick start, real repository layout, screenshots, honest scope/boundaries, security and license pointers.
- Fix repository URLs to `r0ad/echobook` (`REUSE.toml`, `ROADMAP.md`, `.github` templates, self-hosting docs).
- Refresh `ROADMAP.md` and `GOVERNANCE.md` from "M0 design stage" to the actual public-preview state, keeping unfinished items honest.
- Fix `CONTRIBUTING.md` commands and layout to match the real repository.
- Add a release checklist `docs/16-发布与仓库设置.md`: repo name/description/topics, branch protection, Discussions, labels, first release, secrets, Pages, announcement copy.
- Add `CHANGELOG.md` for v0.1.0.
- Fix CI so the advertised badge is truthful: build the app (`pnpm test`, `pnpm build`) instead of a nonexistent lint script; keep docs, license and secret checks.

## Non-goals

- Creating the GitHub repository, pushing, tagging or publishing a release (the user does that).
- Changing runtime behavior, APIs, database schema or dependencies.
- Archiving completed OpenSpec changes (separate decision).

## Impact

- Affected files: `README.md`, `CONTRIBUTING.md`, `ROADMAP.md`, `GOVERNANCE.md`, `REUSE.toml`, `deploy/README.md`, `docs/12-自托管部署设计.md`, `.github/ISSUE_TEMPLATE/config.yml`, `.github/workflows/ci.yml`, new `CHANGELOG.md`, new `docs/16-发布与仓库设置.md`.
- No code paths change; no tests are added or removed.
