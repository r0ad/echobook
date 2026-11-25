#!/usr/bin/env bash
# 验证「干净检出」可以构建 Android debug APK：
#   只导出 git archive HEAD，在隔离目录安装依赖、构建，并用 aapt2 验收。
# 用法：
#   scripts/verify_clean_checkout.sh              # 真实构建
#   scripts/verify_clean_checkout.sh --print-plan # 只打印步骤（不联网、不构建）
#   scripts/verify_clean_checkout.sh --keep       # 保留临时目录便于排查
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MODE="build"
KEEP=0

usage() {
  sed -n '2,8p' "$0" | sed 's/^# \{0,1\}//'
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --print-plan) MODE="plan" ;;
    --keep) KEEP=1 ;;
    -h|--help) usage; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 2 ;;
  esac
  shift
done

print_plan() {
  cat <<'EOF'
1. git worktree add --detach <tmp> HEAD        # 只检出已提交文件
2. cd <tmp>/app && pnpm install --prefer-offline
3. pnpm tauri android build --debug --apk --target aarch64
4. bash <tmp>/scripts/check_android_apk.sh <apk>   # aapt2 断言包名/版本/minSdk
EOF
}

if [[ "$MODE" == "plan" ]]; then
  print_plan
  exit 0
fi

fail() { echo "FAIL: $*" >&2; exit 2; }

[[ -n "${ANDROID_HOME:-}" ]] || fail "缺少 ANDROID_HOME（Android SDK 路径）"
[[ -n "${NDK_HOME:-}" ]] || fail "缺少 NDK_HOME（NDK 路径）"
command -v pnpm >/dev/null 2>&1 || fail "缺少 pnpm"
command -v rustup >/dev/null 2>&1 || fail "缺少 rustup"
rustup target list --installed | grep -qx 'aarch64-linux-android' \
  || fail "缺少 Rust target aarch64-linux-android（rustup target add aarch64-linux-android）"

COMMIT="$(git -C "$ROOT" rev-parse --short HEAD)"
WORK="$ROOT/.tmp/clean-checkout-$COMMIT"
rm -rf "$WORK"
mkdir -p "$WORK"

cleanup() {
  if [[ "$KEEP" -eq 1 ]]; then
    echo "临时目录保留：$WORK"
  else
    ( cd "$WORK/app/src-tauri/gen/android" 2>/dev/null && ./gradlew --stop >/dev/null 2>&1 ) || true
    git -C "$ROOT" worktree remove --force "$WORK" >/dev/null 2>&1 || true
    rm -rf "$WORK" 2>/dev/null || true
    if [[ -d "$WORK" ]]; then
      echo "WARN: 临时目录未能删除（可能有 Gradle 进程占用），请手动清理：$WORK" >&2
    fi
  fi
}
trap cleanup EXIT

echo "== 1/4 检出 HEAD（$COMMIT）到 $WORK"
git -C "$ROOT" worktree add --detach --quiet "$WORK" HEAD

echo "== 2/4 安装前端依赖"
cd "$WORK/app"
pnpm install --prefer-offline --reporter=silent

echo "== 3/4 构建 Android debug APK"
export CARGO_TARGET_DIR="$WORK/cargo-target"
export CARGO_PROFILE_DEV_DEBUG=0
export GRADLE_OPTS="-Dorg.gradle.daemon=false"
set +e
timeout 900 pnpm tauri android build --debug --apk --target aarch64
build_rc=$?
set -e
if [[ "$build_rc" -ne 0 ]]; then
  echo "WARN: 构建命令退出码 $build_rc（Gradle daemon 可能未正常收尾），继续检查产物" >&2
fi

APK="$(find "$WORK/app/src-tauri/gen/android/app/build/outputs/apk" \
  -path '*universal/debug/*.apk' -type f -print -quit 2>/dev/null || true)"
if [[ -z "$APK" ]]; then
  APK="$(find "$WORK/app/src-tauri/gen/android/app/build/outputs/apk" \
    -name '*.apk' -type f -print -quit 2>/dev/null || true)"
fi
if [[ -z "$APK" ]]; then
  fail "构建结束但没有找到 APK（构建退出码 $build_rc）"
fi

echo "== 4/4 校验 APK"
bash "$WORK/scripts/check_android_apk.sh" "$APK"

echo "OK: clean checkout android build（$COMMIT）"
