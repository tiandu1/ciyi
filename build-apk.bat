@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion
REM ============================================================
REM  词忆 ciyi - 一键构建 Release APK (Windows)
REM  用法: 双击本文件，或在项目根目录执行 build-apk.bat
REM ============================================================

cd /d "%~dp0"

node "%~dp0tools\release-gate.cjs" %*
set "RC=%ERRORLEVEL%"
endlocal & exit /b %RC%
