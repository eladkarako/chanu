@echo off
setlocal
call "%~dp0_env.bat"

echo [Chanu] Stopping the running emulator...
"%ADB%" emu kill
if errorlevel 1 (
  echo [HINT] Could not stop an emulator. Is one running, and is adb available?
  exit /b 1
)
echo [Chanu] Emulator stopped.
exit /b 0
