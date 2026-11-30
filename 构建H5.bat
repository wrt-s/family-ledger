@echo off
chcp 65001 >nul
cd /d "%~dp0ledger-uniapp"

rem ============================================================
rem H5 生产构建（Windows）
rem 先复制 .env.example 为 .env.production 并填好 VITE_API_BASE_URL
rem 产物：ledger-uniapp\dist\build\h5
rem ============================================================

if exist ".env.production" (
  for /f "eol=# tokens=1,* delims==" %%a in (.env.production) do set "%%a=%%b"
)

if "%VITE_API_BASE_URL%"=="" echo [WARN] 未设置 VITE_API_BASE_URL，产物将使用本机默认地址（仅适合本地验证）。

rem 项目为扁平结构（无 src/ 目录），必须显式指定输入目录
set "UNI_INPUT_DIR=."
call npm run build:h5

echo [INFO] 构建完成，产物目录：ledger-uniapp\dist\build\h5
pause
