#!/usr/bin/env bash
# desktop_smoke_test.sh — 校验 scripts/smoke_desktop_exe.mjs 的四条路径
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

if command -v powershell >/dev/null 2>&1; then
  check "long-lived process is OK" 0 "OK: desktop process alive" \
    --exe "$(command -v powershell)" \
    --child-arg -NoProfile --child-arg -Command --child-arg "Start-Sleep -Seconds 20" \
    --wait-ms 1500
  # 模拟 DSH 沙箱：子进程 exit 101 + DSH_SESSION_ID → SKIP 而不是 FAIL
  good_log="$(mktemp)"; printf '1 startup begin\n2 setup ok\n' > "$good_log"
  check "log with setup ok passes" 0 "OK: desktop process alive" \
    --exe "$(command -v powershell)" \
    --child-arg -NoProfile --child-arg -Command --child-arg "Start-Sleep -Seconds 20" \
    --wait-ms 1500 --log "$good_log" --require-log
  bad_log="$(mktemp)"; printf '1 startup begin\n' > "$bad_log"
  check "log without setup ok fails" 1 "FAIL:" \
    --exe "$(command -v powershell)" \
    --child-arg -NoProfile --child-arg -Command --child-arg "Start-Sleep -Seconds 20" \
    --wait-ms 1500 --log "$bad_log" --require-log
  rm -f "$good_log" "$bad_log"

  out="$(DSH_SESSION_ID=test node "$SCRIPT" --exe "$(command -v node)" \
    --child-arg -e --child-arg 'process.exit(101)' --wait-ms 1500 2>&1)"; rc=$?
  if [ "$rc" -eq 2 ] && grep -q "SKIP: running inside DSH sandbox" <<<"$out"; then
    echo "ok: DSH sandbox panic is SKIP"; pass=$((pass+1))
  else
    echo "FAIL: DSH sandbox panic is SKIP → exit $rc"; echo "$out"; fail=$((fail+1))
  fi
else
  echo "skip: powershell not available"
fi

echo "RESULT: pass=$pass fail=$fail"
[ "$fail" -eq 0 ]
