@echo off
chcp 65001 >nul
cd /d "%~dp0"

rem 家庭账本 uni-app 本地离线打包 APK（调用同目录 build-apk.ps1）
rem 用法：
rem   双击本文件              默认打 debug 包
rem   build-apk.bat -Check    只检查环境
rem   build-apk.bat -BuildType release

powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0build-apk.ps1" %*
if errorlevel 1 (
  echo.
  echo [ERROR] 打包失败，请查看上方日志。
  pause
  exit /b 1
)
echo.
pause
