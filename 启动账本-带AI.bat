@echo off
setlocal EnableExtensions
cd /d "%~dp0"
rem 若 8090 已在监听，避免再拉起第二个实例（后台任务或已有进程）。
netstat -ano | findstr ":8090" | findstr /I "LISTENING" >nul
if not errorlevel 1 (
  echo [INFO] 8090 已在监听，不再启动第二个实例。
  goto :eof
)

rem Load UTF-8 .env.local via PowerShell. The old cmd for /f path failed when this .bat used LF-only line endings.
if not defined DEEPSEEK_API_KEY if exist ".env.local" (
  for /f "usebackq delims=" %%v in (`powershell -NoProfile -Command "$l=Get-Content -LiteralPath '.env.local' -Encoding UTF8; foreach($x in $l){ if($x -match '^DEEPSEEK_API_KEY=(.+)$'){ $Matches[1]; break } }"`) do set "DEEPSEEK_API_KEY=%%v"
)

if not defined DEEPSEEK_API_KEY (
  echo [WARN] 未配置 DEEPSEEK_API_KEY，一句话记账会走本地规则解析。请检查 .env.local
) else (
  for /f "usebackq delims=" %%n in (`powershell -NoProfile -Command "[Console]::Write($env:DEEPSEEK_API_KEY.Length)"`) do echo [INFO] 已加载 DEEPSEEK_API_KEY（长度=%%n，值已隐藏）
)

chcp 65001 >nul
set "APP_JAR=ledger-app\target\ledger-app-0.0.1-SNAPSHOT.jar"
if exist "ledger-app\target\ledger-app-0.0.1-SNAPSHOT-avatar.jar" (
  set "APP_JAR=ledger-app\target\ledger-app-0.0.1-SNAPSHOT-avatar.jar"
  echo [INFO] 使用含头像接口的新包：ledger-app-0.0.1-SNAPSHOT-avatar.jar
)
java -jar %APP_JAR% --server.port=8090 --deepseek.api-key=%DEEPSEEK_API_KEY%
