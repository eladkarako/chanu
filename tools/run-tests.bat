@echo off
setlocal
call "%~dp0_env.bat"

rem Runs the Node.js test suite (static, build, device and Gradle checks).
rem Examples:
rem   tools\run-tests.bat
rem   tools\run-tests.bat -Tag static,unit
rem   tools\run-tests.bat -Filter version -List
where node >nul 2>nul
if errorlevel 1 (
  echo [Chanu] Node.js was not found on PATH.
  exit /b 1
)

node "%~dp0test\run-tests.js" %*
exit /b %ERRORLEVEL%
