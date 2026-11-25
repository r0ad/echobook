#!/usr/bin/env bash
# 回归：干净检出验证脚本存在、计划完整、导出物含 gradle-wrapper.jar、缺 SDK 不假通过。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
VERIFIER="$ROOT/scripts/verify_clean_checkout.sh"

fail() { echo "FAIL: $*" >&2; exit 1; }

[[ -f "$VERIFIER" ]] || fail "缺少 scripts/verify_clean_checkout.sh"

plan="$(bash "$VERIFIER" --print-plan)"
for step in "git worktree add" "pnpm install" "tauri android build" "check_android_apk.sh"; do
  grep -qF "$step" <<<"$plan" || fail "计划输出缺少：$step"
done

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
git -C "$ROOT" worktree add --detach --quiet "$tmp" HEAD
[[ -f "$tmp/app/src-tauri/gen/android/gradle/wrapper/gradle-wrapper.jar" ]] \
  || fail "检出物中没有 gradle-wrapper.jar"
git -C "$ROOT" worktree remove --force "$tmp" >/dev/null 2>&1 || true

if env -u ANDROID_HOME -u NDK_HOME bash "$VERIFIER" >/dev/null 2>&1; then
  fail "缺少 SDK 时脚本仍以 0 退出"
fi

echo "OK: clean checkout tests"
