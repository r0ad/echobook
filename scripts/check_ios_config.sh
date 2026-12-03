#!/usr/bin/env bash
# 校验 iOS 构建所需的最小 Tauri 配置。可在 Windows(Git Bash) 与 macOS 运行。
# 用法：bash scripts/check_ios_config.sh [--root <仓库根>]
set -euo pipefail

ROOT="."
while [ $# -gt 0 ]; do
  case "$1" in
    --root)
      [ $# -ge 2 ] || { echo "FAIL: --root 需要目录参数" >&2; exit 64; }
      ROOT="$2"
      shift 2
      ;;
    --root=*)
      ROOT="${1#*=}"
      shift
      ;;
    *)
      echo "FAIL: 未知参数 $1" >&2
      exit 64
      ;;
  esac
done

CONF="$ROOT/app/src-tauri/tauri.conf.json"
PKG="$ROOT/app/package.json"
[ -f "$CONF" ] || { echo "FAIL: 缺少 $CONF" >&2; exit 2; }
[ -f "$PKG" ] || { echo "FAIL: 缺少 $PKG" >&2; exit 2; }

node -e '
const fs = require("fs");
const path = require("path");
const [confPath, pkgPath, root] = process.argv.slice(1);
const conf = JSON.parse(fs.readFileSync(confPath, "utf8"));
const pkg = JSON.parse(fs.readFileSync(pkgPath, "utf8"));

const fail = (msg) => {
  console.error("FAIL: " + msg);
  process.exit(3);
};

if (conf.identifier !== "cn.echobook.app") {
  fail("identifier 不是 cn.echobook.app（实际 " + conf.identifier + "）");
}
if (conf.productName !== "EchoBook") {
  fail("productName 不是 EchoBook（实际 " + conf.productName + "）");
}
if (conf.version !== pkg.version) {
  fail("tauri version(" + conf.version + ") 与 package.json(" + pkg.version + ") 不一致");
}

const ios = conf.bundle && conf.bundle.iOS;
const min = ios && ios.minimumSystemVersion;
if (!min) {
  fail("bundle.iOS.minimumSystemVersion 缺失");
}
if (!/^\d+(\.\d+)*$/.test(String(min)) || parseInt(String(min), 10) < 12) {
  fail("bundle.iOS.minimumSystemVersion 低于 12（实际 " + min + "）");
}

const icons = (conf.bundle && conf.bundle.icon) || [];
if (!icons.length) {
  fail("bundle.icon 为空");
}
for (const icon of icons) {
  const p = path.join(root, "app/src-tauri", icon);
  if (!fs.existsSync(p)) {
    fail("图标缺失：" + icon);
  }
}

console.log("OK: ios config");
' "$CONF" "$PKG" "$ROOT"
