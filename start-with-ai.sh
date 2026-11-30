#!/bin/bash
# 一句话记账 · 启动脚本
# 用法：
#   DEEPSEEK_API_KEY="你的key" bash start-with-ai.sh
# 或先 export DEEPSEEK_API_KEY="你的key" 再 bash start-with-ai.sh

cd "$(dirname "$0")"

if [ -z "$DEEPSEEK_API_KEY" ]; then
  echo "提示：未设置 DEEPSEEK_API_KEY，一句话记账功能会返回配置提示。"
  echo "带 Key 启动：DEEPSEEK_API_KEY=\"sk-xxx\" bash $0"
  echo ""
fi

java -jar ledger-app/target/ledger-app-0.0.1-SNAPSHOT.jar \
  --server.port=8090 \
  --deepseek.api-key="${DEEPSEEK_API_KEY}"
