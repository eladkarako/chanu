@echo off
setlocal
call "%~dp0_env.bat"

:menu
cls
echo ============================================================
echo  Chanu manual checks
echo ============================================================
echo   Device: %CHANU_AVD%     Debug app: %CHANU_APP_ID_DEBUG%
echo.
echo   1. Build and install the debug APK
echo   2. Open the app (startup screen)
echo   3. Open Popular threads
echo   4. Open Latest threads
echo   5. Open Latest Images
echo   6. Open a board (enter a board code)
echo   7. Open a thread (enter board + thread id)
echo   8. Show API, image and HTTP caches
echo   9. Show recent app logs / crashes
echo  10. Capture a screenshot into captures\
echo  11. Force-stop the app
echo  12. Clear app data (fresh first-run state)
echo   0. Exit
echo.
set "ACTION="
set /p "ACTION=Choose an action: "

if "%ACTION%"=="12" goto clear-data
if "%ACTION%"=="11" goto force-stop
if "%ACTION%"=="10" goto screenshot
if "%ACTION%"=="9" goto logs
if "%ACTION%"=="8" goto cache
if "%ACTION%"=="7" goto thread
if "%ACTION%"=="6" goto board
if "%ACTION%"=="5" goto images
if "%ACTION%"=="4" goto latest
if "%ACTION%"=="3" goto popular
if "%ACTION%"=="2" goto app
if "%ACTION%"=="1" goto install
if "%ACTION%"=="0" exit /b 0
goto menu

:install
call "%~dp0install-debug.bat"
goto pause

:app
echo [Chanu] Launching %CHANU_APP_ID_DEBUG%...
"%ADB%" shell monkey -p %CHANU_APP_ID_DEBUG% -c android.intent.category.LAUNCHER 1 >nul 2>&1
goto pause

:popular
call "%~dp0open-board.bat" popular
goto pause

:latest
call "%~dp0open-board.bat" latest
goto pause

:images
call "%~dp0open-board.bat" images
goto pause

:board
set "BOARD="
set /p "BOARD=Board code (for example g, v, a): "
if not defined BOARD goto menu
call "%~dp0open-board.bat" %BOARD%
goto pause

:thread
set "BOARD="
set "THREAD="
set /p "BOARD=Board code: "
if not defined BOARD goto menu
set /p "THREAD=Thread id: "
if not defined THREAD goto menu
call "%~dp0open-board.bat" %BOARD% %THREAD%
goto pause

:cache
call "%~dp0show-cache.bat"
goto pause

:logs
call "%~dp0logcat-app.bat"
goto pause

:screenshot
call "%~dp0screenshot.bat"
goto pause

:force-stop
echo [Chanu] Force-stopping %CHANU_APP_ID_DEBUG%...
"%ADB%" shell am force-stop %CHANU_APP_ID_DEBUG%
goto pause

:clear-data
echo [Chanu] Clearing all data for %CHANU_APP_ID_DEBUG%...
"%ADB%" shell pm clear %CHANU_APP_ID_DEBUG%
goto pause

:pause
echo.
pause
goto menu
