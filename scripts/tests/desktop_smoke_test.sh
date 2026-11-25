#!/usr/bin/env bash
# desktop_smoke_test.sh — 校验 scripts/smoke_desktop_exe.mjs 的三种结果
set -u
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SCRIPT="$ROOT/scripts/smoke_desktop_exe.mjs"
fail=0
pass=0

check() {
  local name="$1" expected="$2" want_out="$3"; shift 3
  local out rc
  out="$(node "$SCRIPT" "$@" 2>&1)"; rc=$?
  if [ "$rc" -ne "$expected" ]; then
    echo "FAIL: $name → exit $rc (expected $expected)"; echo "$out"; fail=$((fail+1)); return
  fi
  if ! grep -q "$want_out" <<<"$out"; then
    echo "FAIL: $name → missing '$want_out'"; echo "$out"; fail=$((fail+1)); return
  fi
  echo "ok: $name"
  pass=$((pass+1))
}

if [ ! -f "$SCRIPT" ]; then
  echo "FAIL: missing scripts/smoke_desktop_exe.mjs (RED: implement it)"
  exit 1
fi

check "missing exe is SKIP" 2 "SKIP:" --exe "$ROOT/.tmp/definitely-not-built.exe"
check "fast exit is FAIL" 1 "FAIL:" --exe "$(command -v node)" --child-arg --version --wait-ms 1500

DEFAULT="$ROOT/app/src-tauri/target/release/echobook.exe"
if [ -f "$DEFAULT" ]; then
  check "built exe stays alive" 0 "OK: desktop process alive" --wait-ms 2000
else
  echo "skip: no default built exe"
fi

echo "RESULT: pass=$pass fail=$fail"
[ "$fail" -eq 0 ]
