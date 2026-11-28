@echo off
setlocal

rem Usage: create-test-avd.bat [avd-name] [ram-mb]
rem Defaults: chanu_test, 1500 MB (the low-RAM ceiling used by this project).

if "%~1"=="" (set "AVD_NAME=chanu_test") else (set "AVD_NAME=%~1")
if "%~2"=="" (set "AVD_RAM=1500") else (set "AVD_RAM=%~2")

where node >nul 2>nul
if errorlevel 1 (
  echo [Chanu] Node.js was not found on PATH.
  exit /b 1
)

node "%~dp0create-test-avd.js" -Name "%AVD_NAME%" -RamMb %AVD_RAM%
exit /b %ErrorLevel%
