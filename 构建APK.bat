@echo off
chcp 65001 >nul
cd /d "%~dp0"

rem 命令行本地离线打包 APK 的 Windows 入口
rem 实际脚本：ledger-uniapp\build-apk.ps1
rem 用法：
rem   构建APK.bat
rem   构建APK.bat -Check
rem   构建APK.bat -BuildType release

powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0ledger-uniapp\build-apk.ps1" %*
if errorlevel 1 (
  echo.
  echo [ERROR] 打包失败，请查看上方日志。
  pause
  exit /b 1
)
echo.
pause
