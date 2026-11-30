#!/usr/bin/env bash
# 兼容入口：转到 ledger-uniapp/build-apk.ps1（Windows / Git Bash）
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
PS1="$ROOT/ledger-uniapp/build-apk.ps1"
if command -v cygpath >/dev/null 2>&1; then
  PS1="$(cygpath -w "$PS1")"
fi
if command -v powershell.exe >/dev/null 2>&1; then
  exec powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$PS1" "$@"
fi
echo "[ERROR] 未找到 powershell.exe。请在 PowerShell 中运行：ledger-uniapp/build-apk.ps1" >&2
exit 1
