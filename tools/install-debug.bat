@echo off
setlocal
call "%~dp0_env.bat"

rem Usage: install-debug.bat [abi]
rem ABI defaults to the architecture reported by the connected device.

rem Gradle looks for the build in the current directory. Enter the repository
rem so the script also works when it is started from tools\.
pushd "%CHANU_ROOT%"
call ".\gradlew.bat" :app:assembleDebug --console=plain
set "RC=%ErrorLevel%"
popd
if not "%RC%"=="0" (
  echo [ERROR] Build failed.
  exit /b 1
)

set "ABI=%~1"
set "ABI_FILE=%TEMP%\chanu-abi-%RANDOM%.txt"
if not defined ABI (
  "%ADB%" shell getprop ro.product.cpu.abi > "%ABI_FILE%" 2>nul
  set /p ABI=<"%ABI_FILE%"
  del "%ABI_FILE%" >nul 2>&1
)
if not defined ABI set "ABI=x86_64"

set "APK=%CHANU_ROOT%\build\app\outputs\apk\debug\app-%ABI%-debug.apk"
if not exist "%APK%" (
  echo [ERROR] APK not found: "%APK%"
  echo         Build once, or pass a supported ABI: armeabi-v7a, arm64-v8a, x86, x86_64.
  exit /b 1
)

echo [Chanu] Installing %ABI% debug APK...
"%ADB%" install -r "%APK%"
if errorlevel 1 (
  echo [ERROR] Installation failed.
  exit /b 1
)

echo [Chanu] Installed %CHANU_APP_ID_DEBUG% (%ABI%).
exit /b 0
