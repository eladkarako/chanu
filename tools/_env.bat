@echo off
rem Shared environment for the Chanu helper scripts.
rem Override anything below by setting the variable before calling a script.
rem This file is called with `call`; it must never end the caller's window.

set "CHANU_ROOT=%~dp0.."
for %%I in ("%CHANU_ROOT%") do set "CHANU_ROOT=%%~fI"

if not defined ANDROID_SDK_ROOT if defined ANDROID_HOME set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
if not defined ANDROID_SDK_ROOT if exist "%LOCALAPPDATA%\Android\Sdk" set "ANDROID_SDK_ROOT=%LOCALAPPDATA%\Android\Sdk"

if not defined ADB set "ADB=%ANDROID_SDK_ROOT%\platform-tools\adb.exe"
if not defined EMULATOR set "EMULATOR=%ANDROID_SDK_ROOT%\emulator\emulator.exe"
if not defined CHANU_AVD set "CHANU_AVD=chanu_test"

rem Debug builds carry an applicationIdSuffix, release builds do not.
if not defined CHANU_APP_ID_DEBUG set "CHANU_APP_ID_DEBUG=com.karako.chanu.debug"
if not defined CHANU_APP_ID_RELEASE set "CHANU_APP_ID_RELEASE=com.karako.chanu"

exit /b 0
