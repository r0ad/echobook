#!/usr/bin/env bash
# 校验 Android release AAB：存在、大小合理；--require-signed 时用 jarsigner 断言签名。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP="$ROOT/app"
OUT="$APP/src-tauri/gen/android/app/build/outputs/bundle"
REQUIRE_SIGNED=0

for arg in "$@"; do
  case "$arg" in
    --require-signed) REQUIRE_SIGNED=1 ;;
    *) echo "未知参数：$arg" >&2; exit 64 ;;
  esac
done

if [ ! -d "$OUT" ]; then
  echo "FAIL: 未找到 $OUT（先运行 pnpm tauri android build）" >&2
  exit 2
fi

AAB="$(find "$OUT" -type f -name '*.aab' | sort | tail -1 || true)"
if [ -z "$AAB" ]; then
  echo "FAIL: 没有 AAB 产物（先运行 pnpm tauri android build）" >&2
  exit 2
fi

SIZE="$(wc -c < "$AAB" | tr -d ' ')"
echo "AAB: ${AAB#"$ROOT"/} (${SIZE} bytes)"
if [ "$SIZE" -lt 1000000 ]; then
  echo "FAIL: AAB 小于 1MB，疑似不完整" >&2
  exit 3
fi

LOG="$(mktemp)"
trap 'rm -f "$LOG"' EXIT
# jarsigner 对自签名证书会给出 PKIX/自签名警告，但签名有效时退出码仍为 0；
# 不能用本地化输出文案匹配（中英文环境不同）。
if jarsigner -verify "$AAB" >"$LOG" 2>&1; then
  if grep -qiE "self-signed|自签名|PKIX" "$LOG"; then
    echo "OK: 已签名 $(basename "$AAB")（本地/自签名证书，未做 CA 信任链校验）"
  else
    echo "OK: 已签名 $(basename "$AAB")"
  fi
  exit 0
fi

if [ "$REQUIRE_SIGNED" -eq 1 ]; then
  echo "FAIL: 未签名或签名无效（--require-signed）" >&2
  sed -n '1,8p' "$LOG" >&2
  exit 4
fi

echo "SKIP: 未签名（未加 --require-signed）"
