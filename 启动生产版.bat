@echo off
chcp 65001 >nul
cd /d "%~dp0"

rem ============================================================
rem 生产环境启动脚本（Windows）
rem 用法：
rem   1) 复制 .env.example 为 .env.production，填好真实值
rem   2) 双击本脚本
rem ============================================================

if not exist ".env.production" (
  echo [ERROR] 缺少 .env.production，请先从 .env.example 复制并填写真实配置。
  pause
  exit /b 1
)

rem 逐行加载 .env.production（跳过 # 注释与空行）
for /f "eol=# tokens=1,* delims==" %%a in (.env.production) do (
  set "%%a=%%b"
)

if not exist "ledger-app\target\ledger-app-0.0.1-SNAPSHOT.jar" (
  echo [ERROR] 未找到后端 jar，请先执行 mvn -q -DskipTests package
  pause
  exit /b 1
)

echo [INFO] 以 prod profile 启动后端，端口 %SERVER_PORT% ...
java -jar ledger-app\target\ledger-app-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
pause
