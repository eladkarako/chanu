@echo off
setlocal
call "%~dp0_env.bat"

echo [Chanu] API cache (5-minute TTL):
"%ADB%" shell run-as %CHANU_APP_ID_DEBUG% ls -lR cache/api_cache 2>nul

echo.
echo [Chanu] Glide image cache:
"%ADB%" shell run-as %CHANU_APP_ID_DEBUG% ls -lR cache/image_cache 2>nul

echo.
echo [Chanu] HTTP and Cronet caches:
"%ADB%" shell run-as %CHANU_APP_ID_DEBUG% ls -lR cache/http_cache cache/cronet 2>nul

echo.
echo [Chanu] Board/thread files:
"%ADB%" shell run-as %CHANU_APP_ID_DEBUG% ls -lR cache 2>nul
exit /b 0
