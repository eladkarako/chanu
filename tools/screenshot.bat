@echo off
setlocal
call "%~dp0_env.bat"

set "DIR=%CHANU_ROOT%\captures"
if not exist "%DIR%" mkdir "%DIR%"

for /f "delims=" %%I in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd-HHmmss"') do set "STAMP=%%I"
if not defined STAMP set "STAMP=screen"
set "FILE=%DIR%\chanu-%STAMP%.png"

echo [Chanu] Capturing %FILE%
"%ADB%" exec-out screencap -p > "%FILE%"
if errorlevel 1 (
  echo [ERROR] Screenshot failed.
  exit /b 1
)
echo [OK] Saved %FILE%
exit /b 0
