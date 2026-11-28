::@echo off
chcp 65001 1>nul 2>nul
pushd "%~dp0.."
if not exist "build\logs" mkdir "build\logs"

set "LANG=en_US.UTF-8"
set "LANGUAGE=en_US"
set "LC_ALL=en_US.UTF-8"
set "LC_COLLATE=en_US.UTF-8"
set "LC_CTYPE=en_US.UTF-8"
set "LC_MESSAGES=en_US.UTF-8"
set "LC_NUMERIC=en_US.UTF-8"
set "LC_TIME=en_US.UTF-8"
set "TZ=UTC"
set "NO_COLOR=1"

echo.>"build\logs\__keystore_generate.log"
rem Prefer Node on PATH, then a copy placed in tools\.
set "NODE="
where node.exe >nul 2>nul && set "NODE=node.exe"
if not defined NODE if exist "%~dp0node.exe" set "NODE=%~dp0node.exe"
if not defined NODE (
  echo [ERROR] Node.js was not found. Install it, or put node.exe in tools\.
  popd
  exit /b 1
)

"%NODE%" "%~dp0__keystore_generate.js" 2>&1 | powershell -NoProfile -Command "$input | Tee-Object -FilePath 'build\logs\__keystore_generate.log' -Append"
set "EXIT_CODE=%ERRORLEVEL%"
popd
exit /b %EXIT_CODE%
