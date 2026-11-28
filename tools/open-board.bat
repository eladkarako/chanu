@echo off
setlocal
call "%~dp0_env.bat"

rem Usage: open-board.bat [board] [thread-id]
rem Examples:
rem   open-board.bat popular
rem   open-board.bat g
rem   open-board.bat g 12345678
rem The startup activity is the only exported entry point that understands a
rem board URL, so the deep link is used instead of a direct BoardActivity start.

set "BOARD=%~1"
if not defined BOARD set "BOARD=popular"
set "THREAD=%~2"

if defined THREAD (
  set "URL=https://boards.4chan.org/%BOARD%/res/%THREAD%"
) else (
  set "URL=https://boards.4chan.org/%BOARD%/"
)

echo [Chanu] Opening %URL%
"%ADB%" shell am start -n %CHANU_APP_ID_DEBUG%/com.karako.chanu.activity.StartupActivity -a android.intent.action.VIEW -d "%URL%"
exit /b %ErrorLevel%
