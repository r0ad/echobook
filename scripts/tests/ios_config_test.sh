#!/usr/bin/env bash
# iOS 配置校验脚本的正例/负例测试。可在 Windows(Git Bash) 与 macOS 运行。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
CHECK="$ROOT/scripts/check_ios_config.sh"

fail() { echo "TEST FAIL: $*" >&2; exit 1; }

# 正例：仓库根必须通过
out="$(bash "$CHECK" 2>&1)" || fail "正例应通过，实际失败：$out"
echo "$out" | grep -q "OK: ios config" || fail "正例输出缺少 OK: ios config"

# 负例：复制一份删掉 bundle.iOS 的配置，必须失败并指出字段
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/app/src-tauri"
cp "$ROOT/app/src-tauri/tauri.conf.json" "$tmp/app/src-tauri/"
cp "$ROOT/app/package.json" "$tmp/app/"
cp -R "$ROOT/app/src-tauri/icons" "$tmp/app/src-tauri/icons"

node -e '
const fs = require("fs");
const p = process.argv[1] + "/app/src-tauri/tauri.conf.json";
const c = JSON.parse(fs.readFileSync(p, "utf8"));
delete c.bundle.iOS;
fs.writeFileSync(p, JSON.stringify(c, null, 2));
' "$tmp"

set +e
out="$(bash "$CHECK" --root "$tmp" 2>&1)"
code=$?
set -e
[ "$code" -ne 0 ] || fail "负例应失败，实际 exit=0"
echo "$out" | grep -q "minimumSystemVersion" || fail "负例未指出 minimumSystemVersion：$out"

echo "OK: ios config tests"
