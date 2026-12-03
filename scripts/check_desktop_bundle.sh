# SPDX-FileCopyrightText: 2026 EchoBook contributors
# SPDX-License-Identifier: AGPL-3.0-or-later

#!/usr/bin/env bash
# 断言 Windows 桌面包已生成，且版本与 app/package.json 一致。
set -euo pipefail
cd "$(dirname "$0")/.."
VERSION=$(node -p "require('./app/package.json').version")
BUNDLE="app/src-tauri/target/release/bundle"
NSIS=$(find "$BUNDLE/nsis" -maxdepth 1 -name '*.exe' 2>/dev/null | head -1)
MSI=$(find "$BUNDLE/msi" -maxdepth 1 -name '*.msi' 2>/dev/null | head -1)
[ -n "$NSIS" ] || { echo "FAIL: no NSIS installer under $BUNDLE/nsis"; exit 1; }
[ -n "$MSI" ] || { echo "FAIL: no MSI under $BUNDLE/msi"; exit 1; }
for f in "$NSIS" "$MSI"; do
  size=$(stat -c %s "$f")
  [ "$size" -gt 2000000 ] || { echo "FAIL: $f too small ($size bytes)"; exit 1; }
  case "$f" in *"$VERSION"*) ;; *) echo "FAIL: $f does not carry version $VERSION"; exit 1;; esac
done
echo "OK: $(basename "$NSIS") ($(stat -c %s "$NSIS") bytes)"
echo "OK: $(basename "$MSI") ($(stat -c %s "$MSI") bytes)"
