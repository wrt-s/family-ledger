#!/usr/bin/env bash
# ============================================================
# H5 生产构建（Linux / macOS / Git Bash）
# 用法：
#   VITE_API_BASE_URL=https://api.yourdomain.com bash build-h5.sh
# 或在 ledger-uniapp/.env.production 写好 VITE_API_BASE_URL 后直接 bash build-h5.sh
# 产物：ledger-uniapp/dist/build/h5
# ============================================================
set -euo pipefail
cd "$(dirname "$0")/ledger-uniapp"

ENV_FILE=".env.production"
if [ -f "$ENV_FILE" ]; then
  while IFS= read -r line || [ -n "$line" ]; do
    case "$line" in ''|\#*) continue ;; esac
    key="${line%%=*}"
    val="${line#*=}"
    key="$(echo "$key" | tr -d '[:space:]')"
    [ -z "$key" ] && continue
    export "$key=$val"
  done < "$ENV_FILE"
fi

if [ -z "${VITE_API_BASE_URL:-}" ]; then
  echo "[WARN] 未设置 VITE_API_BASE_URL，产物将使用本机默认地址（仅适合本地验证）。"
fi

# 项目为扁平结构（无 src/ 目录），必须显式指定输入目录
export UNI_INPUT_DIR=.
npm run build:h5

echo "[INFO] 构建完成，产物目录：ledger-uniapp/dist/build/h5"
