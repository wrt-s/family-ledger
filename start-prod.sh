#!/usr/bin/env bash
# ============================================================
# 生产环境启动脚本（Linux / macOS / Git Bash）
# 用法：
#   1) 复制 .env.example 为 .env.production，填好真实值
#   2) bash start-prod.sh
# ============================================================
set -euo pipefail
cd "$(dirname "$0")"

ENV_FILE=".env.production"
if [ ! -f "$ENV_FILE" ]; then
  echo "[ERROR] 缺少 $ENV_FILE，请先从 .env.example 复制并填写真实配置。"
  exit 1
fi

# 安全读取 .env（跳过空行与注释，避免 eval 执行任意代码）
while IFS= read -r line || [ -n "$line" ]; do
  case "$line" in
    ''|\#*) continue ;;
  esac
  key="${line%%=*}"
  val="${line#*=}"
  key="$(echo "$key" | tr -d '[:space:]')"
  [ -z "$key" ] && continue
  export "$key=$val"
done < "$ENV_FILE"

JAR="ledger-app/target/ledger-app-0.0.1-SNAPSHOT.jar"
if [ ! -f "$JAR" ]; then
  echo "[ERROR] 未找到 $JAR，请先执行 mvn -q -DskipTests package"
  exit 1
fi

echo "[INFO] 以 prod profile 启动后端，端口 ${SERVER_PORT:-8090} ..."
exec java -jar "$JAR" --spring.profiles.active=prod
