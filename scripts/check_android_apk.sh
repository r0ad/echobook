#!/usr/bin/env bash
# 校验 Android debug APK 的包名、版本号与 minSdk。
# 用法：scripts/check_android_apk.sh [apk路径]
# 缺省取 app/src-tauri/gen/android/app/build/outputs/apk 下最新的 apk。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APK="${1:-}"

if [[ -z "$APK" ]]; then
  APK="$(find "$ROOT/app/src-tauri/gen/android/app/build/outputs/apk" -name '*.apk' -type f -printf '%T@ %p\n' 2>/dev/null \
    | sort -n | tail -1 | cut -d' ' -f2-)"
fi

if [[ -z "$APK" || ! -f "$APK" ]]; then
  echo "FAIL: 找不到 APK。先运行：cd app && pnpm tauri android build --debug --apk" >&2
  exit 1
fi

AAPT2="${ANDROID_HOME:-D:/Programs/Android/SDK}/build-tools/37.0.0/aapt2.exe"
if [[ ! -x "$AAPT2" ]]; then
  AAPT2="$(command -v aapt2 || true)"
fi
if [[ -z "$AAPT2" || ! -x "$AAPT2" ]]; then
  echo "FAIL: 找不到 aapt2（设置 ANDROID_HOME 或把 aapt2 放进 PATH）" >&2
  exit 1
fi

BADGING="$("$AAPT2" dump badging "$APK")"
fail=0
check() {
  local label="$1" pattern="$2"
  if ! grep -qE "$pattern" <<<"$BADGING"; then
    echo "FAIL: $label 未匹配 /$pattern/" >&2
    fail=1
  fi
}

check "包名 cn.echobook.app" "package: name='cn.echobook.app'"
check "版本号 0.1.0" "versionName='0.1.0'"
check "minSdk 24" "minSdkVersion:'24'|sdkVersion:'24'"

if [[ "$fail" -ne 0 ]]; then
  echo "--- badging 摘要 ---" >&2
  grep -E "^(package|sdkVersion|targetSdkVersion|application-label)" <<<"$BADGING" >&2
  exit 1
fi

echo "OK: $(basename "$APK") → cn.echobook.app / 0.1.0 / minSdk 24"
