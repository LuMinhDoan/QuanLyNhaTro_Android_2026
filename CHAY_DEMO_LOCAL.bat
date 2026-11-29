@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo Starting v2 local database and API. Docker Desktop must be running.
docker compose up -d --build db backend
if errorlevel 1 goto failed
set "LOCAL_ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if not exist "%LOCAL_ADB%" goto noadb
"%LOCAL_ADB%" reverse tcp:5000 tcp:5000
if errorlevel 1 goto noadb
echo Local v2 API: http://127.0.0.1:5000/api/
echo pgAdmin: 127.0.0.1:5434 / qlphongtro
echo Open the v2 Android app. Sign in again after switching from cloud.
pause
exit /b 0
:noadb
echo API started. Connect the Android emulator or USB device, then run this file again.
pause
exit /b 1
:failed
echo Startup failed. Check Docker Desktop and the error above.
pause
exit /b 1